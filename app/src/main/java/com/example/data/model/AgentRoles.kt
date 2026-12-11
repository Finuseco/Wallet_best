package com.example.data.model

/** Agent standard (abonnement) ou Agent global (nommé par l'administration, permanent, sans abonnement). */
fun isAgentRole(role: String?): Boolean {
    val r = role?.trim()?.lowercase()
    return r == "agent" || r == "globalagent"
}

fun isGlobalAgentRole(role: String?): Boolean = role?.trim()?.lowercase() == "globalagent"
