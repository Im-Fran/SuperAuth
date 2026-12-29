package cl.franciscosolis.superauth.spigot

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.md_5.bungee.api.chat.BaseComponent
import net.md_5.bungee.chat.ComponentSerializer

private val LEGACY = LegacyComponentSerializer.builder()
    .character('§').hexColors().useUnusualXRepeatedCharacterHexFormat().build()

/** For what Spigot takes as text: colors and styles stay, clicks and hovers do not. */
fun Component.legacy(): String = LEGACY.serialize(this)

/** For the chat of Spigot, which keeps clicks and hovers. */
fun Component.bungee(): Array<BaseComponent> = ComponentSerializer.parse(GsonComponentSerializer.gson().serialize(this))
