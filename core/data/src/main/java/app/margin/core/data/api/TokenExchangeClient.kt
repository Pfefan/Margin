package app.margin.core.data.api

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Singleton
internal class TokenExchangeClient
    @Inject
    constructor(
        private val httpClient: OkHttpClient,
        private val apiConfig: GarminApiConfig,
    ) {
        fun exchange(apiKey: String): ApiResult<String> {
            val request =
                Request
                    .Builder()
                    .url(apiConfig.baseUrl + GarminHttpClient.TOKEN_PATH)
                    .header("Authorization", "ApiKey $apiKey")
                    .header("Accept", "*/*")
                    .post(ByteArray(0).toRequestBody(null))
                    .build()
            return try {
                httpClient.newCall(request).execute().use { response ->
                    when {
                        response.isSuccessful -> {
                            ApiResult.Success(response.body.string().trim())
                        }

                        response.code == HTTP_UNAUTHORIZED || response.code == HTTP_FORBIDDEN -> {
                            ApiResult.KeyRejected(response.code, GarminHttpClient.TOKEN_PATH)
                        }

                        else -> {
                            ApiResult.HttpFailure(response.code, GarminHttpClient.TOKEN_PATH)
                        }
                    }
                }
            } catch (e: IOException) {
                ApiResult.NetworkFailure(e.message ?: "io error", GarminHttpClient.TOKEN_PATH)
            }
        }
    }
