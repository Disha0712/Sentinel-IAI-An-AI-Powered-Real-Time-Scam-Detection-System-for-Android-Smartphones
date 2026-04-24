package com.example.minorproject.data.model

data class TrustedContact(
    val id: String = System.currentTimeMillis().toString(),
    val name: String,
    val phone: String,
    val relationship: String = "Family",
    val isEmergencyContact: Boolean = false
)
