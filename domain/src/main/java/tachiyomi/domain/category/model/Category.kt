package tachiyomi.domain.category.model

import java.io.Serializable

data class Category(
    val id: Long,
    val name: String,
    val order: Long,
    val flags: Long,
    /** Its entries are hidden until the user unlocks them. */
    val isPrivate: Boolean = false,
    /** It's private and closed, so it comes without its name. */
    val isLocked: Boolean = false,
) : Serializable {

    val isSystemCategory: Boolean = id == UNCATEGORIZED_ID

    companion object {
        const val UNCATEGORIZED_ID = 0L
    }
}
