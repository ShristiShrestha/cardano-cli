package io.sireto.cardano_cli.components

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("app.cardano")
class CardanoProperties {
    lateinit var cardanoNode: String
    lateinit var network: String
    lateinit var era: String
    lateinit var socketFile: String
    lateinit var workingDir: String
}