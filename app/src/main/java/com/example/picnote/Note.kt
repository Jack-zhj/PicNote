package com.example.picnote

data class Note(
    val id: Long = 0L,
    val title: String = "",
    val content: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val images: List<String> = emptyList()
)
