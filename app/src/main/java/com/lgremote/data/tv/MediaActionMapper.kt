package com.lgremote.data.tv

object MediaActionMapper {
    fun seekBack() = "ssap://media.controls/rewind"
    fun seekForward() = "ssap://media.controls/fastForward"
    fun skipBack() = "LEFT"
    fun skipForward() = "RIGHT"
}
