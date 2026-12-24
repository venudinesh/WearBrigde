#!/usr/bin/env python3
"""Cross-platform English migration for WearBridge phone sources.

This is the CI/Linux counterpart of ``english-migration.ps1 -Phone``. It applies
``glossary_phone.json`` (lineMap + literalMap) and ``rewrites_phone.json`` to
``app/src/main``, optionally machine-translates strings that are not yet in the
glossary, caches those translations in ``glossary_phone.auto.json``, and applies
the fork overrides (update repository URLs).

Exit code 0: no CJK characters remain in the processed source files.
Exit code 1: untranslated CJK lines remain (listed in the report).
"""
from __future__ import annotations

import argparse
import html
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any, Callable

CJK_RX = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]")
KT_LITERAL_RX = re.compile(r'"(?:[^"\\]|\\.)*"')
KT_TRIPLE_LITERAL_RX = re.compile(r'"""[\s\S]*?"""')
XML_TAG_SPLIT_RX = re.compile(r"(<[^>]*>)")
XML_ATTR_RX = re.compile(r'(\b[\w:.-]+\s*=\s*")([^"]*)(")|(\b[\w:.-]+\s*=\s*\')([^\']*)(\')')
JSON_STRING_RX = re.compile(r'"(?:[^"\\]|\\.)*"')
SAFE_DIR_NAMES = {"build", ".gradle", ".git"}
PROCESSED_SUFFIXES = {".kt", ".xml", ".json"}

# Tokens that must survive translation untouched.
PROTECT_PATTERNS = [
    re.compile(r"\\u[0-9a-fA-F]{4}"),          # Kotlin unicode escapes
    re.compile(r"\\[nrt\"'\\$]"),                # Kotlin escape sequences
    re.compile(r"\$\{[^{}]*\}"),                 # Kotlin template ${...}
    re.compile(r"\$[A-Za-z_][A-Za-z0-9_]*"),     # Kotlin template $name
    re.compile(r"%(?:\d+\$)?[-+#0-9.]*[sdfxXoc]"),  # printf placeholders
    re.compile(r"\{[A-Za-z0-9_]+\}"),            # {name} placeholders
    re.compile(r"&[A-Za-z#0-9]+;"),              # XML/HTML entities
    re.compile(r"</?[A-Za-z][^>]*>"),            # inline XML tags
    re.compile(r"https?://\S+"),                 # URLs
]

FULLWIDTH_MAP = str.maketrans({
    "，": ", ", "。": ". ", "！": "! ", "？": "? ", "：": ": ", "；": "; ",
    "（": " (", "）": ") ", "【": "[", "】": "]", "「": "\"", "」": "\"",
    "『": "\"", "』": "\"", "、": ", ", "“": "\"", "”": "\"", "‘": "'", "’": "'",
    "《": "\"", "》": "\"", "～": "~", "　": " ",
})


def log(msg: str) -> None:
    print(msg, flush=True)


def load_json(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8-sig"))


def write_json(path: Path, data: Any) -> None:
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def normalize_spacing(text: str) -> str:
    text = re.sub(r"[ \t]{2,}", " ", text).strip()
    return text


def normalize_fullwidth(text: str) -> str:
    return text.translate(FULLWIDTH_MAP)


# --------------------------------------------------------------------------
# Translation service (optional fallback for strings not in the glossary)
# --------------------------------------------------------------------------
class Translator:
    """Small multi-provider zh-CN -> en translator using only the stdlib."""

    def __init__(self, enabled: bool, timeout: int = 30) -> None:
        self.enabled = enabled
        self.timeout = timeout
        self.cache: dict[str, str] = {}
        self.calls = 0
        self.openai_key = os.environ.get("OPENAI_API_KEY", "").strip()
        self.openai_base = os.environ.get("OPENAI_BASE_URL", "https://api.openai.com/v1").rstrip("/")
        self.openai_model = os.environ.get("TRANSLATION_MODEL", "gpt-4o-mini").strip()

    @staticmethod
    def _http(url: str, data: bytes | None = None, headers: dict[str, str] | None = None) -> str:
        req = urllib.request.Request(
            url,
            data=data,
            headers={
                "User-Agent": "WearBridge-English-Automation/1.0",
                **(headers or {}),
            },
        )
        with urllib.request.urlopen(req, timeout=45) as resp:
            return resp.read().decode("utf-8", errors="replace")

    def _openai(self, text: str) -> str:
        prompt = (
            "Translate the following Simplified Chinese UI text to natural, concise English. "
            "Keep placeholders such as __PH0__, ${...}, $name, %1$s and escape sequences exactly unchanged. "
            "Return only the English translation, with no quotes or explanation.\n\n" + text
        )
        payload = {
            "model": self.openai_model,
            "temperature": 0,
            "messages": [
                {"role": "system", "content": "You are a precise software localization translator."},
                {"role": "user", "content": prompt},
            ],
        }
        raw = self._http(
            self.openai_base + "/chat/completions",
            data=json.dumps(payload).encode("utf-8"),
            headers={
                "Content-Type": "application/json",
                "Authorization": "Bearer " + self.openai_key,
            },
        )
        data = json.loads(raw)
        return str(data["choices"][0]["message"]["content"]).strip()

    def _google(self, text: str) -> str:
        url = (
            "https://translate.googleapis.com/translate_a/single?"
            + urllib.parse.urlencode({"client": "gtx", "sl": "zh-CN", "tl": "en", "dt": "t", "q": text})
        )
        data = json.loads(self._http(url))
        return "".join(str(seg[0]) for seg in data[0] if seg and seg[0]).strip()

    def _google_clients5(self, text: str) -> str:
        url = (
            "https://clients5.google.com/translate_a/t?"
            + urllib.parse.urlencode({"client": "dict-chrome-ex", "sl": "zh-CN", "tl": "en", "q": text})
        )
        data = json.loads(self._http(url))
        if isinstance(data, list):
            if data and isinstance(data[0], list):
                return "".join(str(x) for x in data[0]).strip()
            return "".join(str(x) for x in data).strip()
        if isinstance(data, dict):
            return str(data.get("sentences", [{}])[0].get("trans", "")).strip()
        return str(data).strip()

    def _mymemory(self, text: str) -> str:
        if len(text) > 450:
            raise ValueError("text too long for MyMemory")
        url = (
            "https://api.mymemory.translated.net/get?"
            + urllib.parse.urlencode({"q": text, "langpair": "zh-CN|en"})
        )
        data = json.loads(self._http(url))
        if int(data.get("responseStatus", 0)) != 200:
            raise ValueError("mymemory status: " + str(data.get("responseStatus")))
        return html.unescape(str(data["responseData"]["translatedText"])).strip()

    def _providers(self) -> list[tuple[str, Callable[[str], str]]]:
        providers: list[tuple[str, Callable[[str], str]]] = []
        if self.openai_key:
            providers.append(("openai", self._openai))
        providers.extend([
            ("google", self._google),
            ("google-clients5", self._google_clients5),
            ("mymemory", self._mymemory),
        ])
        return providers

    def translate(self, raw: str) -> str:
        if not raw:
            return raw
        if raw in self.cache:
            return self.cache[raw]
        if not self.enabled:
            raise RuntimeError("machine translation is disabled (pass --machine-translate)")
        errors: list[str] = []
        for name, fn in self._providers():
            for attempt in range(1, 4):
                try:
                    self.calls += 1
                    result = fn(raw)
                    result = result.strip()
                    if not result:
                        raise ValueError("empty translation")
                    if CJK_RX.search(result):
                        raise ValueError("translation still contains CJK: " + result[:80])
                    self.cache[raw] = result
                    return result
                except Exception as exc:  # noqa: BLE001 - fall back to the next provider
                    errors.append(f"{name}[{attempt}]: {type(exc).__name__}: {str(exc)[:120]}")
                    time.sleep(min(2 * attempt, 5))
        raise RuntimeError("all translation providers failed: " + " | ".join(errors[-6:]))


def protect_tokens(text: str) -> tuple[str, list[str]]:
    tokens: list[str] = []
    masked = text
    for rx in PROTECT_PATTERNS:
        def repl(match: re.Match[str]) -> str:
            idx = len(tokens)
            tokens.append(match.group(0))
            return f"__PH{idx}__"
        masked = rx.sub(repl, masked)
    return masked, tokens


def restore_tokens(text: str, tokens: list[str], before_restore: Callable[[str], str] | None = None) -> str:
    if before_restore is not None:
        text = before_restore(text)
    for idx, tok in enumerate(tokens):
        text = text.replace(f"__PH{idx}__", tok)
    return text


def translate_plain_text(text: str, translator: Translator) -> str:
    """Translate a plain UI fragment while protecting placeholders."""
    if not CJK_RX.search(text):
        return text
    masked, tokens = protect_tokens(text)
    if not CJK_RX.search(masked):
        return text
    translated = translator.translate(masked)
    translated = restore_tokens(translated, tokens)
    if CJK_RX.search(translated):
        raise RuntimeError("CJK remains after translation: " + translated)
    return translated


def translate_kotlin_content(raw: str, translator: Translator) -> str:
    """Translate raw Kotlin string content and return escaped raw content."""
    masked, tokens = protect_tokens(raw)
    if not CJK_RX.search(masked):
        return raw
    translated = translator.translate(masked)

    def escape_introduced(s: str) -> str:
        # Escapes introduced by the translator (original escapes were protected).
        return s.replace("\\", "\\\\").replace('"', '\\"')

    translated = restore_tokens(translated, tokens, before_restore=escape_introduced)
    if CJK_RX.search(translated):
        raise RuntimeError("CJK remains in Kotlin literal: " + translated)
    return translated


def translate_kotlin_triple_content(raw: str, translator: Translator) -> str:
    masked, tokens = protect_tokens(raw)
    if not CJK_RX.search(masked):
        return raw
    translated = translator.translate(masked)
    translated = restore_tokens(translated, tokens).replace('"""', '\\"\\"\\"')
    if CJK_RX.search(translated):
        raise RuntimeError("CJK remains in Kotlin raw literal: " + translated)
    return translated


def translate_comment_text(text: str, translator: Translator) -> str:
    """Translate a comment body, preserving placeholders and URL/code tags."""
    if not CJK_RX.search(text):
        return text
    masked, tokens = protect_tokens(text)
    if not CJK_RX.search(masked):
        return text
    translated = translator.translate(masked)
    translated = restore_tokens(translated, tokens)
    translated = normalize_fullwidth(translated)
    if CJK_RX.search(translated):
        raise RuntimeError("CJK remains in comment: " + translated)
    return translated


def translate_xml_text(text: str, translator: Translator) -> str:
    masked, tokens = protect_tokens(text)
    if not CJK_RX.search(masked):
        return text
    translated = translator.translate(masked)
    translated = restore_tokens(
        translated,
        tokens,
        before_restore=lambda s: s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"),
    )
    if CJK_RX.search(translated):
        raise RuntimeError("CJK remains in XML text: " + translated)
    return translated


def translate_json_value_token(token: str, translator: Translator) -> str:
    """Translate a JSON string token (including quotes), keeping valid JSON."""
    value = json.loads(token)
    if not isinstance(value, str) or not CJK_RX.search(value):
        return token
    # Keep newlines/tabs as tokens so the MT provider doesn't collapse layout.
    protected_newlines: list[str] = []

    def stash(m: re.Match[str]) -> str:
        protected_newlines.append(m.group(0))
        return f"__NL{len(protected_newlines) - 1}__"

    value2 = re.sub(r"[\r\n\t]", stash, value)
    translated = translate_plain_text(value2, translator)
    for idx, tok in enumerate(protected_newlines):
        translated = translated.replace(f"__NL{idx}__", tok)
    if CJK_RX.search(translated):
        raise RuntimeError("CJK remains in JSON value: " + translated)
    return json.dumps(translated, ensure_ascii=False)


# --------------------------------------------------------------------------
# Main phone migration
# --------------------------------------------------------------------------
class PhoneMigrator:
    def __init__(
        self,
        repo_root: Path,
        source_root: Path,
        tool_dir: Path,
        auto_path: Path,
        translator: Translator,
        check_only: bool,
    ) -> None:
        self.repo_root = repo_root
        self.source_root = source_root
        self.tool_dir = tool_dir
        self.auto_path = auto_path
        self.translator = translator
        self.check_only = check_only
        self.auto_dirty = False

        main_gloss = load_json(tool_dir / "glossary_phone.json")
        auto_gloss: dict[str, Any] = {"version": 1, "derivedFrom": "auto", "lineMap": {}, "literalMap": {}}
        if auto_path.exists():
            try:
                auto_gloss = load_json(auto_path)
            except Exception as exc:  # noqa: BLE001
                log(f"WARNING: ignoring unreadable {auto_path}: {exc}")
        self.auto_gloss = {
            "version": 1,
            "derivedFrom": "Machine translations cached by the English automation workflow. "
                           "Reviewed entries should be moved into glossary_phone.json.",
            "lineMap": dict(auto_gloss.get("lineMap") or {}),
            "literalMap": dict(auto_gloss.get("literalMap") or {}),
        }
        # Main glossary wins over auto entries.
        self.line_map: dict[str, str] = {**self.auto_gloss["lineMap"], **{str(k): str(v) for k, v in (main_gloss.get("lineMap") or {}).items()}}
        self.lit_map: dict[str, str] = {**self.auto_gloss["literalMap"], **{str(k): str(v) for k, v in (main_gloss.get("literalMap") or {}).items()}}
        self.lit_keys = sorted(self.lit_map.keys(), key=len, reverse=True)
        rewrites = load_json(tool_dir / "rewrites_phone.json") if (tool_dir / "rewrites_phone.json").exists() else {}
        self.rewrites = list(rewrites.get("rewrites") or [])

        self.files_changed = 0
        self.lines_translated = 0
        self.rewrites_applied = 0
        self.mt_lines = 0
        self.residual: list[str] = []

    def _add_auto_line(self, trim: str, translated_trim: str) -> None:
        if trim and CJK_RX.search(trim) and not CJK_RX.search(translated_trim):
            if self.auto_gloss["lineMap"].get(trim) != translated_trim:
                self.auto_gloss["lineMap"][trim] = translated_trim
                self.line_map[trim] = translated_trim
                self.auto_dirty = True

    def _add_auto_literal(self, raw: str, translated: str) -> None:
        if raw and CJK_RX.search(raw) and not CJK_RX.search(translated):
            if self.auto_gloss["literalMap"].get(raw) != translated:
                self.auto_gloss["literalMap"][raw] = translated
                self.lit_map[raw] = translated
                self.lit_keys = sorted(self.lit_map.keys(), key=len, reverse=True)
                self.auto_dirty = True

    def _expand_substrings(self, text: str) -> tuple[str, bool]:
        changed = False
        for key in self.lit_keys:
            if key and key in text:
                text = text.replace(key, self.lit_map[key])
                changed = True
        return text, changed

    # ---- glossary (deterministic) pass for a single line -------------------
    def _glossary_line(self, line: str, is_kt: bool) -> tuple[str | None, list[tuple[str, str]]]:
        """Return (new_line_or_None, literal_pairs) using the loaded glossary."""
        trim = line.strip()
        indent = line[: len(line) - len(line.lstrip())]
        if trim in self.line_map:
            candidate = indent + self.line_map[trim]
            if candidate != line and not CJK_RX.search(candidate):
                return candidate, []
        literal_pairs: list[tuple[str, str]] = []
        if is_kt:
            def repl(m: re.Match[str]) -> str:
                token = m.group(0)
                content = token[1:-1]
                if content in self.lit_map:
                    mapped = self.lit_map[content]
                    literal_pairs.append((content, mapped))
                    return '"' + mapped + '"'
                if not CJK_RX.search(content):
                    return token
                mapped, changed = self._expand_substrings(content)
                if changed:
                    if CJK_RX.search(mapped):
                        return token
                    literal_pairs.append((content, mapped))
                    return '"' + mapped + '"'
                return token

            candidate = KT_LITERAL_RX.sub(repl, line)
        else:
            candidate, _changed = self._expand_substrings(line)
        if candidate != line and not CJK_RX.search(candidate):
            return candidate, literal_pairs
        return None, []

    # ---- machine translate a residual line ---------------------------------
    def _mt_line(self, line: str, suffix: str) -> str | None:
        if not self.translator.enabled:
            return None
        try:
            if suffix == ".kt":
                return self._mt_kt_line(line)
            if suffix == ".xml":
                return self._mt_xml_line(line)
            if suffix == ".json":
                return self._mt_json_line(line)
        except Exception as exc:  # noqa: BLE001
            log(f"  MT failed: {exc}")
            return None
        return None

    def _mt_kt_line(self, line: str) -> str | None:
        strings: list[str] = []

        def translate_match(match: re.Match[str]) -> str:
            token = match.group(0)
            if token.startswith('"""'):
                raw = token[3:-3]
                if not CJK_RX.search(raw):
                    return token
                translated = self.lit_map.get(raw)
                if translated is None or CJK_RX.search(translated):
                    translated = translate_kotlin_triple_content(raw, self.translator)
                    self._add_auto_literal(raw, translated)
                strings.append('"""' + translated + '"""')
                return f"\x00KSTR{len(strings) - 1}\x00"
            raw = token[1:-1]
            if not CJK_RX.search(raw):
                return token
            translated = self.lit_map.get(raw)
            if translated is None or CJK_RX.search(translated):
                translated = translate_kotlin_content(raw, self.translator)
                self._add_auto_literal(raw, translated)
            strings.append('"' + translated + '"')
            return f"\x00KSTR{len(strings) - 1}\x00"

        # Protect triple-quoted literals first, then ordinary literals.
        staged = KT_TRIPLE_LITERAL_RX.sub(translate_match, line)
        staged = KT_LITERAL_RX.sub(translate_match, staged)

        # Anything left with CJK can only be a comment (or raw multiline text).
        if CJK_RX.search(staged):
            def translate_comment_fragment(prefix: str, body: str, tail_suffix: str = "") -> str:
                core = body.strip()
                if not core or not CJK_RX.search(core):
                    return prefix + body + tail_suffix
                leading = body[: len(body) - len(body.lstrip())]
                trailing = body[len(body.rstrip()) :]
                translated = translate_comment_text(core, self.translator)
                return prefix + leading + translated + trailing + tail_suffix

            # Inline // or /* comments.
            m = re.search(r"(//|/\*)", staged)
            if m:
                idx = m.start()
                px_end = idx + len(m.group(1))
                prefix = staged[:px_end]
                body = staged[px_end:]
                suffix = ""
                if m.group(1) == "/*" and "*/" in body:
                    pos = body.rfind("*/")
                    suffix = body[pos:]
                    body = body[:pos]
                staged = translate_comment_fragment(prefix, body, suffix)
            else:
                stripped = staged.lstrip()
                indent = staged[: len(staged) - len(stripped)]
                if stripped.startswith("*"):
                    prefix_len = 1 + (len(stripped[1:]) - len(stripped[1:].lstrip()))
                    staged = indent + stripped[:prefix_len] + translate_comment_text(stripped[prefix_len:].strip(), self.translator)
                else:
                    # Entire-line content inside a multi-line comment / raw block.
                    staged = indent + translate_comment_text(stripped.strip(), self.translator)

        # Restore translated string literals.
        for idx, quoted in enumerate(strings):
            staged = staged.replace(f"\x00KSTR{idx}\x00", quoted)
        if CJK_RX.search(staged):
            return None
        return staged

    def _mt_xml_line(self, line: str) -> str | None:
        parts = XML_TAG_SPLIT_RX.split(line)

        def attr_repl(m: re.Match[str]) -> str:
            if m.group(1) is not None:
                pre, val, post = m.group(1), m.group(2), m.group(3)
            else:
                pre, val, post = m.group(4), m.group(5), m.group(6)
            if not CJK_RX.search(val):
                return m.group(0)
            translated = self.lit_map.get(val)
            if translated is None or CJK_RX.search(translated):
                translated = translate_xml_text(val, self.translator).replace('"', "&quot;")
                self._add_auto_literal(val, translated)
            return pre + translated + post

        out: list[str] = []
        for part in parts:
            if not part:
                continue
            if part.startswith("<") and part.endswith(">"):
                out.append(XML_ATTR_RX.sub(attr_repl, part))
            elif CJK_RX.search(part):
                translated = translate_xml_text(part, self.translator)
                self._add_auto_literal(part, translated)
                out.append(translated)
            else:
                out.append(part)
        result = "".join(out)
        return None if CJK_RX.search(result) else result

    def _mt_json_line(self, line: str) -> str | None:
        def repl(m: re.Match[str]) -> str:
            token = m.group(0)
            # Do not translate object keys.
            rest = line[m.end() :]
            if re.match(r"\s*:", rest):
                return token
            try:
                value = json.loads(token)
            except Exception:  # noqa: BLE001
                return token
            if not isinstance(value, str) or not CJK_RX.search(value):
                return token
            translated = translate_json_value_token(token, self.translator)
            self._add_auto_literal(value, json.loads(translated))
            return translated

        result = JSON_STRING_RX.sub(repl, line)
        return None if CJK_RX.search(result) else result

    def _json_plain_from_mapping(self, mapped: str) -> str:
        """Interpret a glossary value (Kotlin/JSON string-literal interior) as plain text."""
        try:
            value = json.loads('"' + mapped + '"')
            return value if isinstance(value, str) else mapped
        except Exception:  # noqa: BLE001
            return mapped.replace('\\"', '"')

    def _migrate_json_file(self, path: Path, text: str, rel: str, rewrote: bool) -> None:
        """Translate JSON string values while leaving keys and punctuation untouched."""
        try:
            json.loads(text)
        except Exception as exc:  # noqa: BLE001
            self.residual.append(f"{rel} :: source JSON is invalid: {exc}")
            return

        out: list[str] = []
        last = 0
        translated_count = 0
        mt_used_here = 0
        for match in JSON_STRING_RX.finditer(text):
            token = match.group(0)
            # Never translate object keys.
            if re.match(r"\s*:", text[match.end():]):
                continue
            raw_inner = token[1:-1]
            try:
                value = json.loads(token)
            except Exception:  # noqa: BLE001
                continue
            if not isinstance(value, str) or not CJK_RX.search(value):
                continue

            translated: str | None = None
            used_mt = False
            mapped = self.lit_map.get(value)
            if mapped is None:
                mapped = self.lit_map.get(raw_inner)
            if mapped is not None and not CJK_RX.search(mapped):
                translated = self._json_plain_from_mapping(mapped)

            if translated is None or CJK_RX.search(translated):
                # Try replacing known Chinese fragments inside a longer value.
                candidate = value
                for key in self.lit_keys:
                    if key and key in candidate:
                        replacement = self._json_plain_from_mapping(self.lit_map[key])
                        candidate = candidate.replace(key, replacement)
                if candidate != value and not CJK_RX.search(candidate):
                    translated = candidate

            if (translated is None or CJK_RX.search(translated)) and self.translator.enabled:
                try:
                    translated = translate_plain_text(value, self.translator)
                    used_mt = True
                except Exception as exc:  # noqa: BLE001
                    log(f"  JSON MT failed in {rel}: {exc}")

            if translated is None or CJK_RX.search(translated):
                self.residual.append(f"{rel} :: {value[:240]}")
                continue

            new_token = json.dumps(translated, ensure_ascii=False)
            if new_token != token:
                out.append(text[last:match.start()])
                out.append(new_token)
                last = match.end()
                translated_count += 1
                if used_mt:
                    self.mt_lines += 1
                    mt_used_here += 1
                    self._add_auto_literal(value, translated)

        new_text = "".join(out) + text[last:] if out else text
        if translated_count and new_text != text:
            try:
                json.loads(new_text)
            except Exception as exc:  # noqa: BLE001
                self.residual.append(f"{rel} :: translated JSON is invalid: {exc}")
                return
            if not self.check_only:
                path.write_text(new_text, encoding="utf-8", newline="\n")
            self.files_changed += 1
            self.lines_translated += translated_count
            if mt_used_here:
                log(f"  {rel}: machine-translated {mt_used_here} JSON value(s)")
        elif CJK_RX.search(new_text):
            # CJK outside string values (normally impossible in valid JSON except keys).
            if not self.residual:
                self.residual.append(f"{rel} :: CJK remains outside translated JSON values")

    # ---- file loop ----------------------------------------------------------
    def migrate_file(self, path: Path) -> None:
        raw = path.read_bytes()
        try:
            text = raw.decode("utf-8-sig")
        except UnicodeDecodeError:
            return
        had_cjk = bool(CJK_RX.search(text))
        original_cjk_count = len(CJK_RX.findall(text))
        rewrote = False
        if self.rewrites:
            norm = text.replace("\r\n", "\n").replace("\r", "\n")
            for rw in self.rewrites:
                src, dst = str(rw.get("from", "")), str(rw.get("to", ""))
                if src and src in norm:
                    norm = norm.replace(src, dst)
                    rewrote = True
                    self.rewrites_applied += 1
            if rewrote:
                text = norm
        if not had_cjk and not rewrote:
            return
        if rewrote and not CJK_RX.search(text):
            # Rewrites removed every Chinese literal in this file.
            if not self.check_only:
                path.write_text(text, encoding="utf-8", newline="\n")
            self.files_changed += 1
            return

        rel = path.relative_to(self.source_root).as_posix()
        if path.suffix == ".json":
            self._migrate_json_file(path, text, rel, rewrote)
            return

        is_kt = path.suffix == ".kt"
        src_lines = text.split("\n")
        out_lines: list[str] = []
        file_changed = rewrote
        mt_used_here = 0

        for raw_line in src_lines:
            line = raw_line.rstrip("\r")
            if not CJK_RX.search(line):
                out_lines.append(line)
                continue
            new_line, _pairs = self._glossary_line(line, is_kt)
            used_mt = False
            if new_line is None:
                mt_line = self._mt_line(line, path.suffix)
                if mt_line is not None and mt_line != line and not CJK_RX.search(mt_line):
                    new_line = mt_line
                    used_mt = True
            if new_line is not None and new_line != line and not CJK_RX.search(new_line):
                out_lines.append(new_line)
                file_changed = True
                self.lines_translated += 1
                if used_mt:
                    self.mt_lines += 1
                    mt_used_here += 1
                if used_mt:
                    self._add_auto_line(line.strip(), new_line.strip())
            else:
                out_lines.append(line)
                self.residual.append(f"{rel} :: {line.strip()}")
        if mt_used_here:
            log(f"  {rel}: machine-translated {mt_used_here} line(s)")
        if file_changed and not self.check_only:
            new_text = "\n".join(out_lines)
            if new_text != raw.decode("utf-8-sig"):
                path.write_text(new_text, encoding="utf-8", newline="\n")
        if file_changed:
            self.files_changed += 1
        # Sanity: original CJK count removed unless residual lines remain.
        _ = original_cjk_count

    def run(self) -> int:
        files = sorted(
            p for p in self.source_root.rglob("*")
            if p.is_file()
            and p.suffix.lower() in PROCESSED_SUFFIXES
            and not any(part in SAFE_DIR_NAMES for part in p.relative_to(self.source_root).parts)
        )
        for path in files:
            self.migrate_file(path)
        log(f"PHONE mode: source={self.source_root} files={len(files)}")
        log(
            f"PHONE: files needing/having translation={self.files_changed} "
            f"lines translated={self.lines_translated} rewrites={self.rewrites_applied} "
            f"machine-translated lines={self.mt_lines} residual={len(self.residual)}"
        )
        if self.residual:
            log("PHONE: untranslated lines (add to glossary_phone.json or enable MT):")
            for item in self.residual[:200]:
                log("  " + item)
            if len(self.residual) > 200:
                log(f"  ... and {len(self.residual) - 200} more")
        if self.auto_dirty and not self.check_only:
            write_json(self.auto_path, self.auto_gloss)
            log(f"PHONE: updated auto glossary {self.auto_path}")
        return 1 if self.residual else 0


# --------------------------------------------------------------------------
# Fork overrides
# --------------------------------------------------------------------------
def apply_overrides(repo_root: Path, overrides_path: Path, check_only: bool) -> int:
    cfg = load_json(overrides_path)
    replacements = [(str(r["from"]), str(r["to"])) for r in cfg.get("replacements", [])]
    changed = 0
    for sub in ("app/src/main", "app/src/test", "app/src/androidTest"):
        root = repo_root / sub
        if not root.exists():
            continue
        for path in sorted(root.rglob("*")):
            if not path.is_file() or path.suffix.lower() not in {".kt", ".xml", ".json"}:
                continue
            try:
                text = path.read_text(encoding="utf-8-sig")
            except Exception:  # noqa: BLE001
                continue
            new = text
            for src, dst in replacements:
                if src in new:
                    new = new.replace(src, dst)
            if new != text:
                changed += 1
                if not check_only:
                    path.write_text(new, encoding="utf-8", newline="\n")
    errors: list[str] = []
    for item in cfg.get("verifyContains", []):
        rel = str(item["path"])
        needle = str(item["text"])
        target = repo_root / rel
        content = target.read_text(encoding="utf-8-sig") if target.exists() else ""
        if needle not in content:
            errors.append(f"{rel} does not contain required text: {needle}")
    log(f"OVERRIDES: files updated={changed} errors={len(errors)}")
    for err in errors:
        log("  ERROR: " + err)
    if check_only and changed:
        # In check mode we still report whether overrides are needed; they are
        # intentionally applied by CI, so this is informational only.
        pass
    return 1 if errors else 0


# --------------------------------------------------------------------------
# Unit-test localization (deterministic)
# --------------------------------------------------------------------------
def apply_test_localize(repo_root: Path, config_path: Path, check_only: bool) -> int:
    """Apply exact upstream->localized replacements to unit tests.

    Upstream unit tests assert Chinese strings produced by the production code.
    ``test_localize.json`` maps those exact expectation blocks to the English
    output while preserving intentional Chinese sample data. Missing blocks are
    reported (upstream may have edited the test) but are not fatal by themselves;
    the unit-test run is the source of truth.
    """
    if not config_path.exists():
        return 0
    cfg = load_json(config_path)
    applied = 0
    missing: list[str] = []
    files_changed = 0
    for rel, blocks in (cfg.get("files") or {}).items():
        path = repo_root / rel
        if not path.exists():
            missing.append(f"{rel} (file missing)")
            continue
        text = path.read_text(encoding="utf-8-sig").replace("\r\n", "\n").replace("\r", "\n")
        original = text
        for idx, block in enumerate(blocks or []):
            src = str(block.get("from", ""))
            dst = str(block.get("to", ""))
            if not src:
                continue
            if src in text:
                text = text.replace(src, dst, 1)
                applied += 1
            elif dst and dst in text:
                # Already localized (idempotent re-run).
                continue
            else:
                missing.append(f"{rel} block#{idx + 1}")
        if text != original:
            files_changed += 1
            if not check_only:
                path.write_text(text, encoding="utf-8", newline="\n")
    log(f"TEST-LOCALIZE: files updated={files_changed} blocks applied={applied} missing={len(missing)}")
    for item in missing[:100]:
        log("  WARNING: test-localization block not found (upstream test changed?): " + item)
    return 0


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--repo-root", default="", help="Repository root (defaults to two levels above app/src/main)")
    ap.add_argument("--source-root", default="", help="Source root (default: <repo-root>/app/src/main)")
    ap.add_argument("--tool-dir", default=str(Path(__file__).resolve().parent))
    ap.add_argument("--auto-glossary", default="")
    ap.add_argument("--overrides", default="")
    ap.add_argument("--test-localize", default="", help="Test-localization config (default: <tool-dir>/test_localize.json)")
    ap.add_argument("--skip-test-localize", action="store_true")
    ap.add_argument("--machine-translate", action="store_true", help="Translate glossary misses via MT and cache them")
    ap.add_argument("--check", action="store_true", help="Report only; do not write files")
    ap.add_argument("--report", default="")
    args = ap.parse_args(argv)

    tool_dir = Path(args.tool_dir).resolve()
    if args.source_root:
        source_root = Path(args.source_root).resolve()
        repo_root = Path(args.repo_root).resolve() if args.repo_root else source_root.parents[2]
    elif args.repo_root:
        repo_root = Path(args.repo_root).resolve()
        source_root = repo_root / "app" / "src" / "main"
    else:
        repo_root = Path.cwd().resolve()
        source_root = repo_root / "app" / "src" / "main"
    auto_path = Path(args.auto_glossary).resolve() if args.auto_glossary else tool_dir / "glossary_phone.auto.json"
    default_overrides = tool_dir / "fork_overrides.json"
    overrides_path = (
        Path(args.overrides).resolve()
        if args.overrides
        else (default_overrides if default_overrides.exists() else None)
    )
    test_localize_path = (
        Path(args.test_localize).resolve()
        if args.test_localize
        else tool_dir / "test_localize.json"
    )

    log("=== english-migration (phone, cross-platform) ===")
    translator = Translator(enabled=args.machine_translate)
    migrator = PhoneMigrator(repo_root, source_root, tool_dir, auto_path, translator, args.check)
    rc = migrator.run()
    if overrides_path and not args.check:
        rc = max(rc, apply_overrides(repo_root, overrides_path, args.check))
    elif overrides_path and args.check:
        rc = max(rc, apply_overrides(repo_root, overrides_path, check_only=True))
    if not args.skip_test_localize and not args.source_root:
        apply_test_localize(repo_root, test_localize_path, args.check)

    # Final safety scan across all source files (including any extension not processed).
    leftover: list[str] = []
    for path in sorted(source_root.rglob("*")):
        if not path.is_file() or any(part in SAFE_DIR_NAMES for part in path.relative_to(source_root).parts):
            continue
        try:
            content = path.read_text(encoding="utf-8-sig")
        except Exception:  # noqa: BLE001
            continue
        if CJK_RX.search(content):
            cjk_lines = [ln.strip() for ln in content.splitlines() if CJK_RX.search(ln)]
            leftover.append(f"{path.relative_to(source_root).as_posix()} :: {cjk_lines[0][:120]} ({len(cjk_lines)} line(s))")
    if leftover:
        log(f"PHONE: full-source CJK scan found residual in {len(leftover)} file(s):")
        for item in leftover[:100]:
            log("  " + item)
        rc = 1
    else:
        log("PHONE: full-source CJK scan residual=0")
    log(f"PHONE: machine translation calls={translator.calls} cache={len(translator.cache)}")
    if args.report:
        report_path = Path(args.report)
        report_path.parent.mkdir(parents=True, exist_ok=True)
        report_path.write_text("\n".join(migrator.residual) + "\n", encoding="utf-8")
    return rc


if __name__ == "__main__":
    sys.exit(main())
