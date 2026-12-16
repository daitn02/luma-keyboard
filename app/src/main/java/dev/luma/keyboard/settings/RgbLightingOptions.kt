package dev.luma.keyboard.settings

import org.json.JSONObject

/** [ambient] effects paint a moving scene beneath translucent key faces instead of lighting the key edges. */
enum class RgbEffect(val label: String,val ambient: Boolean=false,val tinted: Boolean=false) {
    RAINBOW_WAVE("Sóng cầu vồng"), STATIC_RAINBOW("Cầu vồng tĩnh"),
    COLOR_CYCLE("Đổi màu"), BREATHING("Nhịp thở",tinted=true), REACTIVE("Sáng theo phím",tinted=true), RIPPLE("Sóng lan khi gõ",tinted=true),
    SMOKE("Khói màu",ambient=true,tinted=true), KOI("Cá koi",ambient=true), WATER("Gợn nước",ambient=true,tinted=true),
    AURORA("Cực quang",ambient=true), FIREFLIES("Đom đóm",ambient=true,tinted=true),
    SAKURA("Hoa anh đào",ambient=true), SNOW("Tuyết rơi",ambient=true), STARS("Bầu trời sao",ambient=true),
    BUBBLES("Bong bóng",ambient=true,tinted=true)
}
enum class RgbTone(val label: String,val hue: Float) {
    RED("Đỏ",0f), ORANGE("Cam",30f), YELLOW("Vàng",60f), GREEN("Lục",120f),
    CYAN("Lam",190f), BLUE("Chàm",240f), VIOLET("Tím",285f)
}
data class RgbLightingOptions(
    val enabled: Boolean=false,
    val effect: RgbEffect=RgbEffect.RAINBOW_WAVE,
    val brightness: Int=65,
    val speed: Int=3,
    val rainbow: Boolean=true,
    val tone: RgbTone=RgbTone.VIOLET
) {
    fun normalized()=copy(brightness=brightness.coerceIn(15,100),speed=speed.coerceIn(1,5))
}
internal object RgbOptionsCodec {
    fun encode(value: RgbLightingOptions)=value.normalized().let {o -> JSONObject().apply {
        put("enabled",o.enabled);put("effect",o.effect.name);put("brightness",o.brightness)
        put("speed",o.speed);put("rainbow",o.rainbow);put("tone",o.tone.name)
    }.toString()}
    fun decode(raw: String?): RgbLightingOptions=runCatching {
        val j=JSONObject(raw ?: "{}");val d=RgbLightingOptions()
        // Unknown future effects must not silently start an unrelated animation.
        val effect=RgbEffect.entries.find {it.name==j.optString("effect",d.effect.name)} ?: return d
        RgbLightingOptions(j.optBoolean("enabled",false),effect,j.optInt("brightness",65),j.optInt("speed",3),
            j.optBoolean("rainbow",true),RgbTone.entries.find {it.name==j.optString("tone",d.tone.name)} ?: d.tone).normalized()
    }.getOrDefault(RgbLightingOptions())
}
