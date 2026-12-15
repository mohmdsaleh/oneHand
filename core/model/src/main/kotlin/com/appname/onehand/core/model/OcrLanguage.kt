package com.appname.onehand.core.model

import kotlinx.serialization.Serializable

/** Which languages the screen-text reader looks for; one language is faster and more accurate than two. */
@Serializable
enum class OcrLanguage(val tess: String) {
    BOTH("ara+eng"), ARABIC("ara"), ENGLISH("eng"),
}
