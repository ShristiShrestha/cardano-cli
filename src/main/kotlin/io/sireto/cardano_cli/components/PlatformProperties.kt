package io.sireto.cardano_cli.components

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("app.artano")
class PlatformProperties {
    lateinit var postAuctionReceiver: String
}