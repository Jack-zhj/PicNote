package com.example.picnote

data class Note(
    val id: Long = 0L,
    val title: String = "",
    val content: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val images: List<String> = emptyList(),
    /** 0 表示正常便签；大于 0 表示进入回收站的时间戳。 */
    val deletedAt: Long = 0L
)

data class Draft(
    /** 草稿来源便签：0 表示新建便签，大于 0 表示从已有便签编辑产生。 */
    val noteId: Long = 0L,
    val title: String = "",
    val content: String = "",
    val images: List<String> = emptyList(),
    /** 草稿期间新增、可安全删除的图片文件。 */
    val ownedImages: List<String> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isEmpty: Boolean
        get() = title.isBlank() && content.isBlank() && images.isEmpty()
}
