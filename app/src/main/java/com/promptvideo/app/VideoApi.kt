
package com.promptvideo.app

/**
 * Video üretim isteği.
 */
data class VideoRequest(
    val prompt: String,
    val style: String,
    val durationSeconds: Int,
    val aspectRatio: String = "9:16",
    val provider: String = "AUTO"
)

/**
 * Sunucudan dönecek üretim işi.
 */
data class VideoJob(
    val jobId: String,
    val status: VideoJobStatus,
    val progress: Int = 0,
    val videoUrl: String? = null,
    val errorMessage: String? = null
)

enum class VideoJobStatus {
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED
}

/**
 * Tüm video motorlarının uygulayacağı ortak arayüz.
 */
interface VideoProvider {
    val providerName: String

    suspend fun createVideo(request: VideoRequest): VideoJob

    suspend fun checkStatus(jobId: String): VideoJob
}

/**
 * Video sunucusuyla iletişim için ortak API sözleşmesi.
 */
interface VideoApi {
    suspend fun generate(request: VideoRequest): VideoJob

    suspend fun getStatus(jobId: String): VideoJob
}
