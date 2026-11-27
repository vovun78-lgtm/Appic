package com.example.appic.utils.cloud

class CloudProvider(
    val id: String,
    val title: String,
    val baseUrl: String,
    val loginHint: String,
    val passwordHint: String,
    val helpUrl: String
) {
    companion object {
        const val YANDEX = "yandex"
        const val MAILRU = "mailru"
        const val CUSTOM = "custom"

        val ALL: List<CloudProvider> = listOf(
            CloudProvider(
                YANDEX,
                "Яндекс Диск",
                "https://webdav.yandex.ru",
                "Логин на Яндексе (без @yandex.ru)",
                "Пароль приложения типа «Файлы WebDAV»",
                "https://id.yandex.ru/security/app-passwords"
            ),
            CloudProvider(
                MAILRU,
                "Облако Mail.ru",
                "https://webdav.cloud.mail.ru",
                "Полный адрес почты, например ivan@mail.ru",
                "Пароль для внешнего приложения",
                "https://account.mail.ru/user/2-step-auth/passwords/"
            ),
            CloudProvider(
                CUSTOM,
                "Другой WebDAV (Nextcloud, свой сервер)",
                "",
                "Логин на сервере",
                "Пароль или пароль приложения",
                ""
            )
        )

        fun titles(): Array<String> = ALL.map { it.title }.toTypedArray()

        fun indexById(id: String?): Int {
            val i = ALL.indexOfFirst { it.id == id }
            return if (i >= 0) i else 0
        }
    }
}