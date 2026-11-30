package app.margin.core.data.api

internal sealed interface ApiResult<out T> {
    data class Success<T>(
        val value: T,
    ) : ApiResult<T>

    data class NoContent(
        val path: String,
    ) : ApiResult<Nothing>

    data class HttpFailure(
        val code: Int,
        val path: String,
    ) : ApiResult<Nothing>

    data class KeyRejected(
        val code: Int,
        val path: String,
    ) : ApiResult<Nothing>

    data class NetworkFailure(
        val cause: String,
        val path: String,
    ) : ApiResult<Nothing>

    data class ParseFailure(
        val cause: String,
        val path: String,
    ) : ApiResult<Nothing>
}

internal inline fun <T, R> ApiResult<T>.map(transform: (T) -> R): ApiResult<R> =
    when (this) {
        is ApiResult.Success -> ApiResult.Success(transform(value))
        is ApiResult.NoContent -> this
        is ApiResult.HttpFailure -> this
        is ApiResult.KeyRejected -> this
        is ApiResult.NetworkFailure -> this
        is ApiResult.ParseFailure -> this
    }
