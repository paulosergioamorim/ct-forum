package br.edu.ctforum.content.attachment.internal

import jakarta.annotation.PreDestroy
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.stereotype.Component
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.model.NoSuchKeyException
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import java.net.URI
import java.time.Duration
import java.time.Instant

/**
 * Where the files are (plan attachments door 4). [publicEndpoint] is the address browsers reach, which signed urls must
 * carry because the host is part of the signature. [pathStyle] is what RustFS needs.
 */
@ConfigurationProperties("forum.storage")
data class StorageProperties(
    val endpoint: URI,
    val publicEndpoint: URI,
    val region: String,
    val bucket: String,
    val accessKey: String,
    val secretKey: String,
    val pathStyle: Boolean = true,
)

/** A url the client sends the bytes to with `PUT`, and the headers it must send with them. */
data class PresignedUpload(
    val url: String,
    val headers: Map<String, String>,
)

/** An object of the bucket and when it was written, by the clock of the storage. */
data class StoredObject(
    val key: String,
    val writtenAt: Instant,
)

/** The one place that talks to the S3 compatible storage. */
@Component
@EnableConfigurationProperties(StorageProperties::class)
class ObjectStorage(
    private val properties: StorageProperties,
) {
    private val credentials =
        StaticCredentialsProvider.create(AwsBasicCredentials.create(properties.accessKey, properties.secretKey))
    private val configuration = S3Configuration.builder().pathStyleAccessEnabled(properties.pathStyle).build()

    private val client =
        S3Client
            .builder()
            .endpointOverride(properties.endpoint)
            .region(Region.of(properties.region))
            .credentialsProvider(credentials)
            .serviceConfiguration(configuration)
            .build()

    private val presigner =
        S3Presigner
            .builder()
            .endpointOverride(properties.publicEndpoint)
            .region(Region.of(properties.region))
            .credentialsProvider(credentials)
            .serviceConfiguration(configuration)
            .build()

    /**
     * Signs `Content-Length`, `Content-Type` and `If-None-Match: *` (plan attachments door 3): the storage refuses
     * another size or type, and a second upload to the same key.
     */
    fun presignPut(
        key: String,
        contentType: String,
        size: Long,
        validFor: Duration,
    ): PresignedUpload {
        val signed =
            presigner.presignPutObject { request ->
                request.signatureDuration(validFor).putObjectRequest {
                    it
                        .bucket(properties.bucket)
                        .key(key)
                        .contentType(contentType)
                        .contentLength(size)
                        .ifNoneMatch("*")
                }
            }
        // `Content-Length` and `Host` are signed too, but every HTTP client writes them by itself.
        return PresignedUpload(signed.url().toString(), mapOf("Content-Type" to contentType, "If-None-Match" to "*"))
    }

    /** The storage answers the download with [disposition] as its `Content-Disposition`. */
    fun presignGet(
        key: String,
        validFor: Duration,
        disposition: String,
    ): String =
        presigner
            .presignGetObject { request ->
                request.signatureDuration(validFor).getObjectRequest {
                    it.bucket(properties.bucket).key(key).responseContentDisposition(disposition)
                }
            }.url()
            .toString()

    /** The size of the object, or null when there is none. */
    fun sizeOf(key: String): Long? =
        try {
            client.headObject { it.bucket(properties.bucket).key(key) }.contentLength()
        } catch (_: NoSuchKeyException) {
            null
        }

    /** Up to [length] bytes from the start of an object that is not empty, or null when there is none. */
    fun head(
        key: String,
        length: Int,
    ): ByteArray? =
        try {
            client.getObjectAsBytes { it.bucket(properties.bucket).key(key).range("bytes=0-${length - 1}") }.asByteArray()
        } catch (_: NoSuchKeyException) {
            null
        }

    /** Deleting an object that is not there succeeds. */
    fun delete(key: String) {
        client.deleteObject { it.bucket(properties.bucket).key(key) }
    }

    /** Every object whose key starts with [prefix], read a page of at most 1000 at a time. */
    fun pages(prefix: String): Sequence<List<StoredObject>> =
        client
            .listObjectsV2Paginator { it.bucket(properties.bucket).prefix(prefix) }
            .asSequence()
            .map { page -> page.contents().map { StoredObject(it.key(), it.lastModified()) } }

    @PreDestroy
    fun close() {
        presigner.close()
        client.close()
    }
}
