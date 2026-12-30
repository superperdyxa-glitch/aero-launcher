package com.aerolaunch.data

import androidx.annotation.StringRes
import com.aerolaunch.R
import org.json.JSONObject
import java.util.UUID

enum class AccountType(@StringRes val titleRes: Int) {
    OFFLINE(R.string.account_offline),
    MICROSOFT(R.string.account_microsoft)
}

/** Игровой аккаунт: оффлайн-ник или Microsoft (с токенами и скином). */
data class Account(
    val id: String = UUID.randomUUID().toString(),
    val type: AccountType = AccountType.OFFLINE,
    val name: String = "Player",
    val uuid: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAt: Long = 0,
    val skinUrl: String = "",
    val capeUrl: String = ""
)

fun Account.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("type", type.name)
    put("name", name)
    put("uuid", uuid)
    put("accessToken", accessToken)
    put("refreshToken", refreshToken)
    put("expiresAt", expiresAt)
    put("skinUrl", skinUrl)
    put("capeUrl", capeUrl)
}

fun accountFromJson(o: JSONObject): Account = Account(
    id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
    type = runCatching { AccountType.valueOf(o.optString("type")) }
        .getOrDefault(AccountType.OFFLINE),
    name = o.optString("name").ifEmpty { "Player" },
    uuid = o.optString("uuid"),
    accessToken = o.optString("accessToken"),
    refreshToken = o.optString("refreshToken"),
    expiresAt = o.optLong("expiresAt"),
    skinUrl = o.optString("skinUrl"),
    capeUrl = o.optString("capeUrl")
)

/** UUID без дефисов -> формат 8-4-4-4-12 (так его ждёт Minecraft). */
fun dashedUuid(id: String): String =
    if (id.length == 32) {
        "${id.substring(0, 8)}-${id.substring(8, 12)}-${id.substring(12, 16)}-" +
            "${id.substring(16, 20)}-${id.substring(20)}"
    } else {
        id
    }
