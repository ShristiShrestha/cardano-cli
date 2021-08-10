package io.sireto.cardano_cli.components

import org.springframework.boot.context.properties.ConfigurationProperties
import kotlin.properties.Delegates

@ConfigurationProperties("app.cardano.log")
class LogProperties {
    var deleteTemporaryScriptFiles by Delegates.notNull<Boolean>()
    var cliResponses by Delegates.notNull<Boolean>()
    var cliCommands by Delegates.notNull<Boolean>()
    var onErrorOnly by Delegates.notNull<Boolean>()
}