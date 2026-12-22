package com.liro.model

import java.io.IOException

/** Por qué una canción no suena. La UI enseña un texto por motivo. */
enum class PlaybackIssue { UNAVAILABLE, REGION, PREMIUM, AGE, PRIVATE, BLOCKED, OFFLINE, UNKNOWN }

/** Qué hace el reproductor con una canción que no suena: cuenta atrás, reintento, otra versión, o parada sin siguiente. */
enum class RecoveryStep { WAITING, RETRYING, ALTERNATIVE, FAILED }

/** La cuenta atrás antes de reintentar. */
const val RETRY_DELAY_MS = 3_000L

/** YouTube no entrega el audio de una canción, con el motivo ya traducido (NewPipe no sale de `data/remote/youtube`). */
class SongUnavailableException(val issue: PlaybackIssue, cause: Throwable? = null) : IOException(issue.name, cause)
