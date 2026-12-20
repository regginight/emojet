package app.emojet.keyboard.emoji

// FICHIER GÉNÉRÉ par scripts/generate_skin_tones.py depuis Unicode CLDR 49.0.0
// (licence Unicode-3.0, voir documentation/THIRD_PARTY_NOTICES.md). Ne pas modifier à la main.

/**
 * Emojis acceptant une teinte de peau : « base forme_teinte_moyenne » (129 emojis).
 * [SkinTone.apply] remplace la teinte moyenne 🏽 par la teinte choisie.
 */
internal object SkinToneData {
    val MEDIUM_FORMS: Map<String, String> by lazy {
        RAW.trim().lines().associate { line ->
            val (base, toned) = line.trim().split(' ')
            base to toned
        }
    }

    private const val RAW = """
        👋 👋🏽
        🤚 🤚🏽
        🖐️ 🖐🏽
        ✋ ✋🏽
        🖖 🖖🏽
        👌 👌🏽
        🤌 🤌🏽
        🤏 🤏🏽
        ✌️ ✌🏽
        🤞 🤞🏽
        🤟 🤟🏽
        🤘 🤘🏽
        🤙 🤙🏽
        👈 👈🏽
        👉 👉🏽
        👆 👆🏽
        🖕 🖕🏽
        👇 👇🏽
        ☝️ ☝🏽
        👍 👍🏽
        👎 👎🏽
        ✊ ✊🏽
        👊 👊🏽
        🤛 🤛🏽
        🤜 🤜🏽
        👏 👏🏽
        🙌 🙌🏽
        👐 👐🏽
        🤲 🤲🏽
        🤝 🤝🏽
        🙏 🙏🏽
        ✍️ ✍🏽
        💅 💅🏽
        🤳 🤳🏽
        💪 💪🏽
        🦵 🦵🏽
        🦶 🦶🏽
        👂 👂🏽
        🦻 🦻🏽
        👃 👃🏽
        👶 👶🏽
        🧒 🧒🏽
        👦 👦🏽
        👧 👧🏽
        🧑 🧑🏽
        👱 👱🏽
        👨 👨🏽
        🧔 🧔🏽
        👨‍🦰 👨🏽‍🦰
        👨‍🦱 👨🏽‍🦱
        👨‍🦳 👨🏽‍🦳
        👨‍🦲 👨🏽‍🦲
        👩 👩🏽
        👩‍🦰 👩🏽‍🦰
        👩‍🦱 👩🏽‍🦱
        👩‍🦳 👩🏽‍🦳
        👩‍🦲 👩🏽‍🦲
        🧓 🧓🏽
        👴 👴🏽
        👵 👵🏽
        🙍 🙍🏽
        🙎 🙎🏽
        🙅 🙅🏽
        🙆 🙆🏽
        💁 💁🏽
        🙋 🙋🏽
        🧏 🧏🏽
        🙇 🙇🏽
        🤦 🤦🏽
        🤷 🤷🏽
        👮 👮🏽
        🕵️ 🕵🏽
        💂 💂🏽
        🥷 🥷🏽
        👷 👷🏽
        🤴 🤴🏽
        👸 👸🏽
        👳 👳🏽
        👲 👲🏽
        🧕 🧕🏽
        🤵 🤵🏽
        👰 👰🏽
        🤰 🤰🏽
        🤱 🤱🏽
        👼 👼🏽
        🎅 🎅🏽
        🤶 🤶🏽
        🦸 🦸🏽
        🦹 🦹🏽
        🧙 🧙🏽
        🧚 🧚🏽
        🧛 🧛🏽
        🧜 🧜🏽
        🧝 🧝🏽
        💆 💆🏽
        💇 💇🏽
        🚶 🚶🏽
        🧍 🧍🏽
        🧎 🧎🏽
        🏃 🏃🏽
        💃 💃🏽
        🕺 🕺🏽
        🕴️ 🕴🏽
        👯 👯🏽
        🧖 🧖🏽
        🧗 🧗🏽
        🏇 🏇🏽
        🏂 🏂🏽
        🏌️ 🏌🏽
        🏄 🏄🏽
        🚣 🚣🏽
        🏊 🏊🏽
        ⛹️ ⛹🏽
        🏋️ 🏋🏽
        🚴 🚴🏽
        🚵 🚵🏽
        🤸 🤸🏽
        🤼 🤼🏽
        🤽 🤽🏽
        🤾 🤾🏽
        🤹 🤹🏽
        🧘 🧘🏽
        🛀 🛀🏽
        🛌 🛌🏽
        👭 👭🏽
        👫 👫🏽
        👬 👬🏽
        💏 💏🏽
        💑 💑🏽
    """
}
