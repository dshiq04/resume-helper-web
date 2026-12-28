"""多语言报错消息（对应 Java I18nConfig / MessageUtils / ErrorMessage）。

语言标识从请求头 Accept-Language 解析（zh-CN / zh-TW / en / ja / ko / ru），
翻译文件位于 app/i18n/messages_<locale>.properties；未命中时回退异常中文原文。
"""

from __future__ import annotations

from functools import lru_cache
from pathlib import Path

from app.core.context import language_var

DEFAULT_LANGUAGE = "zh-CN"
SUPPORTED_LANGUAGES = ("zh-CN", "zh-TW", "en", "ja", "ko", "ru")
I18N_DIR = Path(__file__).resolve().parents[1] / "i18n"

# Java Locale 语言代码 -> 文件名/语言标识
_LANGUAGE_KEYS = {
    "zh-CN": "zh_CN",
    "zh-TW": "zh_TW",
    "en": "en",
    "ja": "ja",
    "ko": "ko",
    "ru": "ru",
}


def resolve_language(header: str | None) -> str:
    """完全参照 Java I18nConfig.resolve 的逻辑解析 Accept-Language。"""
    if not header or not header.strip():
        return DEFAULT_LANGUAGE
    for part in header.split(","):
        tag = part.split(";")[0].strip()
        language = _from_tag(tag)
        if language:
            return language
    return DEFAULT_LANGUAGE


def _from_tag(tag: str) -> str | None:
    if not tag:
        return None
    pieces = tag.lower().split("-", 1)
    lang = pieces[0]
    region = pieces[1].upper() if len(pieces) == 2 and pieces[1].strip() else ""
    if region:
        candidate = f"{lang}-{region}"
        if candidate.lower() == "zh-cn":
            return "zh-CN"
        if candidate.lower() == "zh-tw":
            return "zh-TW"
        if candidate.lower() in ("zh-hk", "zh-hant"):
            return "zh-TW"
        if candidate in ("en", "ja", "ko", "ru"):
            return candidate
        return None
    if lang == "zh":
        return DEFAULT_LANGUAGE
    if lang in ("en", "ja", "ko", "ru"):
        return lang
    return None


@lru_cache(maxsize=8)
def _load_messages(language: str) -> dict[str, str]:
    key = _LANGUAGE_KEYS.get(language, "zh_CN")
    path = I18N_DIR / f"messages_{key}.properties"
    messages: dict[str, str] = {}
    if not path.exists():
        return messages
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or line.startswith("!"):
            continue
        if "=" in line:
            name, value = line.split("=", 1)
        elif ":" in line:
            name, value = line.split(":", 1)
        else:
            continue
        messages[name.strip()] = value.strip()
    return messages


def translate(key: str | None, fallback: str | None) -> str:
    lang = language_var.get()
    messages = _load_messages(lang)
    if key and key in messages:
        return messages[key]
    if fallback is not None:
        return fallback
    return key or ""


def translate_error(code: str | None, fallback: str | None) -> str:
    key = code.strip().upper() if code and code.strip() else "INVALID_PARAMS"
    return translate(key, fallback)
