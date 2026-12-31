package com.lgremote.domain

import kotlinx.serialization.Serializable

@Serializable
data class TvProfile(
    val id: String,
    val name: String,
    val ip: String,
    val mac: String? = null,
    val uuid: String? = null,
    val clientKey: String? = null,
    val secure: Boolean = true,
    val autoConnect: Boolean = true,
    val lastConnectedAt: Long = 0
)

@Serializable
data class QuickApp(val appId: String, val title: String, val iconUrl: String? = null)

@Serializable
data class LaunchPoint(val id: String, val title: String, val iconUrl: String? = null)

sealed interface ConnectionState {
    data object Idle : ConnectionState
    data object Discovering : ConnectionState
    data object Connecting : ConnectionState
    data object AwaitingApproval : ConnectionState
    data object AwaitingPin : ConnectionState
    data object Connected : ConnectionState
    data object Reconnecting : ConnectionState
    data class Failed(val reason: String) : ConnectionState
}

enum class ControlMode { REMOTE, MEDIA, TRACKPAD }

enum class RemoteButton(val wireName: String) {
    ZERO("0"), ONE("1"), TWO("2"), THREE("3"), FOUR("4"), FIVE("5"),
    SIX("6"), SEVEN("7"), EIGHT("8"), NINE("9"),
    UP("UP"), DOWN("DOWN"), LEFT("LEFT"), RIGHT("RIGHT"), ENTER("ENTER"),
    BACK("BACK"), HOME("HOME"), EXIT("EXIT"), MENU("MENU"), INFO("INFO"),
    MUTE("MUTE"), VOLUME_UP("VOLUMEUP"), VOLUME_DOWN("VOLUMEDOWN"),
    CHANNEL_UP("CHANNELUP"), CHANNEL_DOWN("CHANNELDOWN"),
    RED("RED"), GREEN("GREEN"), YELLOW("YELLOW"), BLUE("BLUE"),
    PLAY("PLAY"), PAUSE("PAUSE"), STOP("STOP"), REWIND("REWIND"),
    FAST_FORWARD("FASTFORWARD")
}
