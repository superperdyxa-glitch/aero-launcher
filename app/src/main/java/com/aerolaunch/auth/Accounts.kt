package com.aerolaunch.auth

import com.aerolaunch.L10n
import com.aerolaunch.R
import com.aerolaunch.net.Http
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Данные для входа по коду (device-code flow): показываем пользователю. */
data class DeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresInSeconds: Int,
    val intervalSeconds: Int
)

/** Токены Microsoft-уровня. */
data class MsTokens(
    val access: String,
    val refresh: String,
    val expiresAt: Long
)

/** Готовая игровая сессия Minecraft. */
data class McSession(
    val accessToken: String,
    val uuid: String,
    val name: String,
    val skinUrl: String,
    val capeUrl: String
)

/**
 * Вход через Microsoft (device-code flow) -> Xbox Live -> XSTS -> Minecraft.
 *
 * Нужен собственный Client ID приложения Azure (бесплатно):
 * portal.azure.com -> App registrations -> New registration -> «Accounts in any
 * organizational directory and personal Microsoft accounts» -> Authentication ->
 * «Allow public client flows» = Yes. Значение Application (client) ID вставляется
 * в настройках лаунчера.
 */
object MicrosoftAuth {

    private const val AUTHORITY = "https://login.microsoftonline.com/consumers/oauth2/v2.0"
    private const val SCOPE = "XboxLive.signin offline_access openid profile"

    /** Шаг 1: получаем код, который пользователь вводит на microsoft.com/link. */
    fun deviceCode(clientId: String): DeviceCode {
        val json = Http.postForm(
            "$AUTHORITY/devicecode",
            mapOf("client_id" to clientId, "scope" to SCOPE)
        )
        return DeviceCode(
            deviceCode = json.getString("device_code"),
            userCode = json.getString("user_code"),
            verificationUri = json.optString("verification_uri", "https://microsoft.com/link"),
            expiresInSeconds = json.optInt("expires_in", 900),
            intervalSeconds = json.optInt("interval", 5)
        )
    }

    /**
     * Шаг 2: опрашиваем токен. Возвращает токены или null, пока вход не подтверждён.
     * Бросает исключение, если код истёк или пользователь отказался.
     */
    fun pollMsTokens(clientId: String, deviceCode: String): MsTokens? {
        val (status, body) = Http.postRaw(
            "$AUTHORITY/token",
            form(
                mapOf(
                    "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                    "client_id" to clientId,
                    "device_code" to deviceCode
                )
            ),
            "application/x-www-form-urlencoded",
            emptyMap()
        )
        val json = JSONObject(body)
        if (json.has("access_token")) return toTokens(json)
        return when (json.optString("error")) {
            "authorization_pending", "slow_down" -> null
            "expired_token", "authorization_declined" ->
                throw IllegalStateException(L10n.t(R.string.diag_auth_expired))

            else -> throw IllegalStateException(
                json.optString("error_description", L10n.t(R.string.diag_auth_failed, status))
            )
        }
    }

    /** Обновление токена Microsoft по refresh_token. */
    fun refreshMsTokens(clientId: String, refreshToken: String): MsTokens {
        val json = Http.postForm(
            "$AUTHORITY/token",
            mapOf(
                "grant_type" to "refresh_token",
                "client_id" to clientId,
                "refresh_token" to refreshToken,
                "scope" to SCOPE
            )
        )
        return toTokens(json)
    }

    /** Шаг 3: полный путь до игровой сессии Minecraft. */
    fun session(msToken: String): McSession {
        val (xblToken, userHash) = xboxLogin(msToken)
        val xstsToken = xstsAuthorize(xblToken)
        val minecraftToken = minecraftLogin(userHash, xstsToken)
        return minecraftProfile(minecraftToken)
    }

    /** Обновление игровой сессии: профиль по свежему токену Minecraft. */
    fun minecraftProfile(minecraftToken: String): McSession {
        val json = Http.json(
            "https://api.minecraftservices.com/minecraft/profile",
            mapOf("Authorization" to "Bearer $minecraftToken")
        )
        val skins = json.optJSONArray("skins")
        val capes = json.optJSONArray("capes")
        return McSession(
            accessToken = minecraftToken,
            uuid = json.getString("id"),
            name = json.getString("name"),
            skinUrl = skins?.optJSONObject(0)?.optString("url") ?: "",
            capeUrl = capes?.optJSONObject(0)?.optString("url") ?: ""
        )
    }

    // ------------------------------------------------------------- внутреннее

    private fun xboxLogin(msToken: String): Pair<String, String> {
        val body = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("AuthMethod", "RPS")
                put("SiteName", "user.auth.xboxlive.com")
                put("RpsTicket", "d=$msToken")
            })
            put("RelyingParty", "http://auth.xboxlive.com")
            put("TokenType", "JWT")
        }
        val json = Http.postJson("https://user.auth.xboxlive.com/user/authenticate", body.toString())
        val token = json.getString("Token")
        val userHash = json.getJSONObject("DisplayClaims")
            .getJSONArray("xui").getJSONObject(0).getString("uhs")
        return token to userHash
    }

    private fun xstsAuthorize(xblToken: String): String {
        val body = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("SandboxId", "RETAIL")
                put("UserTokens", JSONArray().put(xblToken))
            })
            put("RelyingParty", "rp://api.minecraftservices.com/")
            put("TokenType", "JWT")
        }
        return Http.postJson("https://xsts.auth.xboxlive.com/xsts/authorize", body.toString())
            .getString("Token")
    }

    private fun minecraftLogin(userHash: String, xstsToken: String): String {
        val body = JSONObject().apply {
            put("identityToken", "XBL3.0 x=$userHash;$xstsToken")
        }
        return Http.postJson(
            "https://api.minecraftservices.com/authentication/login_with_xbox",
            body.toString()
        ).getString("access_token")
    }

    private fun toTokens(json: JSONObject): MsTokens = MsTokens(
        access = json.getString("access_token"),
        refresh = json.optString("refresh_token"),
        expiresAt = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000
    )

    private fun form(values: Map<String, String>): String =
        values.entries.joinToString("&") { "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}" }
}
