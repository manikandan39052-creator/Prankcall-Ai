"""Context-aware AI conversation engine with Ollama, optional OpenAI-compatible LLM, and fallback."""

from __future__ import annotations

import random
import re
from dataclasses import dataclass
from typing import Any, Dict, List, Optional

import httpx

from ai.characters import resolve_character
from ai.prompts import build_system_prompt
from config import Settings

REFUSAL_PATTERNS = [
    r"\bstop\s+calling\b",
    r"\bdon'?t\s+call\b",
    r"\bdo\s+not\s+call\b",
    r"\bwrong\s+number\b",
    r"\bremove\s+my\s+number\b",
    r"\bopt\s*out\b",
    r"\bblock\b",
    r"\bnot\s+interested\b",
    r"\bleave\s+me\s+alone\b",
    r"\bhang\s+up\b",
    r"போன்\s*பண்ணாத",
    r"வேண்டாம்",
    r"தவறான\s*எண்",
]


@dataclass
class AgentReply:
    text: str
    provider: str
    character: Dict[str, Any]
    should_end_call: bool = False
    opt_out_requested: bool = False


class ConversationEngine:
    """Generates natural, disclosing, non-repetitive AI voice agent turns."""

    def __init__(self, settings: Settings) -> None:
        self.settings = settings

    def detect_opt_out(self, message: str) -> bool:
        low = (message or "").lower()
        return any(re.search(pat, low) for pat in REFUSAL_PATTERNS)

    def build_opening_greeting(
        self,
        character_key: str,
        recipient_name: str,
        language: str,
    ) -> AgentReply:
        char = resolve_character(character_key)
        lang = _normalize_lang(language)
        name = (recipient_name or "Friend").strip() or "Friend"
        tpl = char["greeting_templates"].get(lang) or char["greeting_templates"]["English"]
        return AgentReply(
            text=tpl.format(name=name),
            provider="ai-disclosure-greeting",
            character=char,
        )

    async def generate_reply(
        self,
        character_key: str,
        recipient_name: str,
        language: str,
        scenario: str,
        history: List[Dict[str, str]],
        user_message: str,
    ) -> AgentReply:
        char = resolve_character(character_key)
        lang = _normalize_lang(language)
        name = (recipient_name or "Friend").strip() or "Friend"
        clean_user = (user_message or "").strip()

        if not clean_user and not history:
            return self.build_opening_greeting(char["id"], name, lang)

        # Immediately honor opt-out / refusal without arguing or attempting to continue.
        if self.detect_opt_out(clean_user):
            bye = {
                "Thanglish": "Sorry to bother you! Naan unga number-ai opt-out list-la add panren. Have a great day, bye!",
                "Tamil": "தொந்தரவு செய்ததற்கு மன்னிக்கவும்! உங்கள் எண்ணை நீக்கிவிடுகிறேன். நன்றி, வணக்கம்!",
                "English": "Sorry to bother you! I will add your number to the opt-out list right away. Take care, goodbye!",
            }[lang]
            return AgentReply(
                text=bye,
                provider="safety-opt-out",
                character=char,
                should_end_call=True,
                opt_out_requested=True,
            )

        used_ai_lines = {
            str(m.get("content", "")).strip()
            for m in history
            if str(m.get("role", m.get("sender", ""))).lower() in ("assistant", "ai")
        }

        system_prompt = build_system_prompt(char["id"], name, lang, scenario)

        # 1. Try local Ollama LLM if configured/selected.
        if self.settings.llm_provider == "ollama" and self.settings.ollama_base_url:
            llm_text = await self._try_ollama(system_prompt, history, clean_user)
            if llm_text and llm_text not in used_ai_lines:
                return AgentReply(text=llm_text, provider=f"ollama:{self.settings.ollama_model}", character=char)

        # 2. Try optional OpenAI-compatible hosted LLM endpoint.
        if self.settings.compatible_llm_base_url and self.settings.compatible_llm_api_key:
            hosted_text = await self._try_openai_compatible(system_prompt, history, clean_user)
            if hosted_text and hosted_text not in used_ai_lines:
                return AgentReply(
                    text=hosted_text,
                    provider=f"compatible-llm:{self.settings.compatible_llm_model or 'default'}",
                    character=char,
                )

        # 3. Context-aware, non-repetitive rule-based fallback.
        fallback = self._rule_based_reply(
            char=char,
            name=name,
            lang=lang,
            scenario=scenario,
            user_message=clean_user,
            used=used_ai_lines,
            turn=len([m for m in history if str(m.get("role", m.get("sender", ""))).lower() in ("user", "recipient")]) + 1,
        )
        should_end = any(w in clean_user.lower() for w in ("bye", "goodbye", "tata", "போய் வருகிறேன்"))
        return AgentReply(
            text=fallback,
            provider="rule-based-fallback",
            character=char,
            should_end_call=should_end,
        )

    async def check_ollama_health(self) -> Dict[str, Any]:
        try:
            async with httpx.AsyncClient(timeout=2.0) as client:
                resp = await client.get(f"{self.settings.ollama_base_url}/api/tags")
                if resp.status_code == 200:
                    models = [m.get("name", "") for m in resp.json().get("models", [])]
                    return {"available": True, "models": models, "selected_model": self.settings.ollama_model}
        except Exception:
            pass
        return {"available": False, "models": [], "selected_model": self.settings.ollama_model}

    async def _try_ollama(
        self, system_prompt: str, history: List[Dict[str, str]], user_message: str
    ) -> Optional[str]:
        msgs = [{"role": "system", "content": system_prompt}]
        for turn in history[-10:]:
            role = "assistant" if str(turn.get("role", turn.get("sender", ""))).lower() in ("assistant", "ai") else "user"
            content = str(turn.get("content", turn.get("text", ""))).strip()
            if content:
                msgs.append({"role": role, "content": content})
        msgs.append({"role": "user", "content": user_message})

        try:
            async with httpx.AsyncClient(timeout=10.0) as client:
                resp = await client.post(
                    f"{self.settings.ollama_base_url}/api/chat",
                    json={
                        "model": self.settings.ollama_model,
                        "messages": msgs,
                        "stream": False,
                        "options": {"temperature": 0.85, "num_predict": 110},
                    },
                )
            if resp.status_code == 200:
                text = ((resp.json().get("message") or {}).get("content") or "").strip()
                return text.replace("\n", " ").strip('"') if text else None
        except Exception:
            return None
        return None

    async def _try_openai_compatible(
        self, system_prompt: str, history: List[Dict[str, str]], user_message: str
    ) -> Optional[str]:
        msgs = [{"role": "system", "content": system_prompt}]
        for turn in history[-10:]:
            role = "assistant" if str(turn.get("role", turn.get("sender", ""))).lower() in ("assistant", "ai") else "user"
            content = str(turn.get("content", turn.get("text", ""))).strip()
            if content:
                msgs.append({"role": role, "content": content})
        msgs.append({"role": "user", "content": user_message})

        try:
            async with httpx.AsyncClient(timeout=12.0) as client:
                resp = await client.post(
                    f"{self.settings.compatible_llm_base_url}/chat/completions",
                    headers={"Authorization": f"Bearer {self.settings.compatible_llm_api_key}"},
                    json={
                        "model": self.settings.compatible_llm_model or "gpt-4o-mini",
                        "messages": msgs,
                        "max_tokens": 110,
                        "temperature": 0.85,
                    },
                )
            if resp.status_code == 200:
                choices = resp.json().get("choices") or []
                if choices:
                    text = ((choices[0].get("message") or {}).get("content") or "").strip()
                    return text.replace("\n", " ").strip('"') if text else None
        except Exception:
            return None
        return None

    def _rule_based_reply(
        self,
        char: Dict[str, Any],
        name: str,
        lang: str,
        scenario: str,
        user_message: str,
        used: set[str],
        turn: int,
    ) -> str:
        low = user_message.lower()
        snippet = " ".join([w.strip(".,!?") for w in user_message.split() if len(w.strip(".,!?")) > 1][:4]) or "that"

        if any(k in low for k in ("bye", "goodbye", "tata")):
            return {
                "Thanglish": f"Haha super pesuneenga {name}! PrankCall AI side-la irundhu bye—have a great day!",
                "Tamil": f"ரொம்ப நன்றி {name}! பிராங்க்கால் ஏஐ சார்பாக வணக்கம்!",
                "English": f"Thanks for the laughs, {name}! Have an awesome day—bye from PrankCall AI!",
            }[lang]

        if any(k in low for k in ("vishayam", "what", "enna", "why", "என்ன", "ஏன்")):
            candidates = {
                "Thanglish": [
                    f"Actually, unga friend-ku oru funny '{scenario}' message sollanum {name}! Neenga guess pannunga—chocolate case-aa illa alien snack-aa?",
                    f"Scenario '{scenario}'! Fridge-la irundha last chocolate missing—unga comedy alibi enna {name}?",
                ],
                "Tamil": [
                    f"உங்கள் நண்பர் சொன்ன '{scenario}' காமெடி தகவல் பற்றி பேச வந்தேன் {name}! நீங்க guess பண்ணுங்க!",
                    f"மிகவும் ஜாலியான '{scenario}' கதை இது {name}! உங்களுக்கு இதுக்கு முன்னாடி இப்படியொரு கால் வந்திருக்கா?",
                ],
                "English": [
                    f"Your friend set up a playful '{scenario}' joke for you, {name}! Take a wild guess what clue #1 is!",
                    f"It's a lighthearted mystery: the final chocolate bar vanished right before snack time, {name}. Any suspects?",
                ],
            }[lang]
        else:
            candidates = {
                "Thanglish": [
                    f"Haha semma answer '{snippet}', {name}! En notebook-la comedy clue #{turn}-aa ezhudhiten—innoru funny guess irukka?",
                    f"Oh '{snippet}' ah! {char['name']} totally impressed, {name}! Indha '{scenario}' quiz-la neenga pass!",
                    f"Wait {name}, '{snippet}' nu sonneenga—adhu ketta udane background comedy music start aagiduchu!",
                ],
                "Tamil": [
                    f"வாவ் {name}! '{snippet}' என்ற பதில் செம்ம ஜாலியா இருக்கு! குறிப்பு #{turn}-ல எழுதிட்டேன்!",
                    f"சூப்பர் {name}! '{scenario}' விளையாட்டில் நீங்க முன்னணியில் இருக்கீங்க!",
                ],
                "English": [
                    f"Love that answer, '{snippet}'! Logging comedy clue #{turn} for {name}. Want one more silly question?",
                    f"Hearing '{snippet}' just made {char['name']}'s day, {name}! You just earned top marks in '{scenario}'.",
                    f"Plot twist on turn #{turn}, {name}! '{snippet}' is going straight onto the imaginary corkboard!",
                ],
            }[lang]

        fresh = [c for c in candidates if c not in used]
        if fresh:
            return random.choice(fresh)
        return f"{candidates[0]} (Clue #{turn}, {name}!)"


def _normalize_lang(language: str) -> str:
    low = (language or "").lower()
    if "thanglish" in low:
        return "Thanglish"
    if "tamil" in low:
        return "Tamil"
    return "English"
