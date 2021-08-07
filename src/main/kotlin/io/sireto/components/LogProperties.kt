package io.sireto.components

import org.springframework.boot.context.properties.ConfigurationProperties
import kotlin.properties.Delegates

@ConfigurationProperties("app.log")
class LogProperties {
    var deleteTemporaryScriptFiles by Delegates.notNull<Boolean>()
    var logCardanoCliResponse by Delegates.notNull<Boolean>()
    var logCardanoCliCommand by Delegates.notNull<Boolean>()
    var logCardanoCliOutputOnErrorOnly by Delegates.notNull<Boolean>()
}