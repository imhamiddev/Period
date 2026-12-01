package dev.imhamid.period.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What the server says about the app and about this account (app_status). */
@Serializable
data class AppStatus(
    val enabled: Boolean = true,
    val message: String? = null,
    val blocked: Boolean = false,
    val reason: String? = null,
    val admin: Boolean = false,
)

@Serializable
data class AdminStats(
    val users: Int = 0,
    val her: Int = 0,
    val partner: Int = 0,
    @SerialName("no_role") val noRole: Int = 0,
    @SerialName("new_7d") val new7d: Int = 0,
    val blocked: Int = 0,
    @SerialName("errors_24h") val errors24h: Int = 0,
    val enabled: Boolean = true,
    val message: String? = null,
)

@Serializable
data class AdminUserRow(
    val id: String,
    val name: String? = null,
    val role: String? = null,
    val email: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val blocked: Boolean = false,
)

@Serializable
data class AdminUserFull(
    val id: String,
    val name: String? = null,
    val role: String? = null,
    val email: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("last_sign_in_at") val lastSignInAt: String? = null,
    @SerialName("pair_code") val pairCode: String? = null,
    @SerialName("cycle_length") val cycleLength: Int? = null,
    @SerialName("period_length") val periodLength: Int? = null,
    val onboarded: Boolean = false,
    @SerialName("birth_date") val birthDate: String? = null,
    @SerialName("height_cm") val heightCm: Double? = null,
    @SerialName("weight_kg") val weightKg: Double? = null,
    @SerialName("partner_name") val partnerName: String? = null,
    @SerialName("has_pair") val hasPair: Boolean = false,
    val coins: Int? = null,
    val blocked: Boolean = false,
    @SerialName("block_reason") val blockReason: String? = null,
    val errors: Int = 0,
)

@Serializable
data class ErrorLog(
    val id: Long,
    val at: String,
    @SerialName("user_id") val userId: String? = null,
    val email: String? = null,
    val name: String? = null,
    val place: String? = null,
    val message: String? = null,
    val version: String? = null,
    val device: String? = null,
)

@Serializable
data class SentNotif(
    val id: Long,
    val title: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("to_user") val toUser: String? = null,
    @SerialName("to_name") val toName: String? = null,
)

/** A notification from the owner, as the app receives it (admin_notifs). */
@Serializable
data class InboxNotif(
    val id: Long,
    val title: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
)
