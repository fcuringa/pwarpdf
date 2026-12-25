package app.privatepdf.data

import okio.BufferedSink
import okio.BufferedSource

internal inline fun <R> BufferedSource.use(block: (BufferedSource) -> R): R {
    try {
        return block(this)
    } finally {
        close()
    }
}

internal inline fun <R> BufferedSink.use(block: (BufferedSink) -> R): R {
    try {
        return block(this)
    } finally {
        close()
    }
}
