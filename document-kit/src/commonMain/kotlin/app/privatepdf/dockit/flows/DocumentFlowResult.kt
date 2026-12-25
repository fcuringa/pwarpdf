package app.privatepdf.dockit.flows

sealed class DocumentFlowResult<out T> {
    data class Success<T>(val value: T) : DocumentFlowResult<T>()
    data object Cancelled : DocumentFlowResult<Nothing>()
    data class Failure(val error: Throwable) : DocumentFlowResult<Nothing>()
}
