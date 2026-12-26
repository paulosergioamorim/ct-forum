package br.edu.ctforum.support

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.context.DynamicPropertyRegistrar
import org.springframework.test.context.TestPropertySource
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.model.S3Exception
import java.net.URI
import java.time.Duration

private const val ACCESS_KEY = "forum"
private const val SECRET_KEY = "forum-secret"
private const val BUCKET = "forum-attachments"
private const val PORT = 9000

class RustFsContainer : GenericContainer<RustFsContainer>("rustfs/rustfs:1.0.7") {
    val endpoint: URI get() = URI("http://$host:${getMappedPort(PORT)}")
}

/** The object storage of the compose stack, in a container, with its private bucket. */
@TestConfiguration(proxyBeanMethods = false)
class StorageTestConfig {
    @Bean
    fun rustfs(): RustFsContainer =
        RustFsContainer()
            .withEnv("RUSTFS_ACCESS_KEY", ACCESS_KEY)
            .withEnv("RUSTFS_SECRET_KEY", SECRET_KEY)
            .withExposedPorts(PORT)
            .waitingFor(Wait.forHttp("/health").forPort(PORT))
            .also {
                it.start()
                createBucket(it.endpoint)
            }

    @Bean
    fun storageProperties(rustfs: RustFsContainer) =
        DynamicPropertyRegistrar { registry ->
            registry.add("forum.storage.endpoint") { rustfs.endpoint.toString() }
            registry.add("forum.storage.access-key") { ACCESS_KEY }
            registry.add("forum.storage.secret-key") { SECRET_KEY }
            registry.add("forum.storage.bucket") { BUCKET }
        }

    private fun createBucket(endpoint: URI) {
        S3Client
            .builder()
            .endpointOverride(endpoint)
            .region(Region.US_EAST_1)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(ACCESS_KEY, SECRET_KEY)))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build()
            .use { client -> retryWhileStarting { client.createBucket { it.bucket(BUCKET) } } }
    }

    /** `/health` answers before RustFS takes writes: on a loaded machine the first calls get 503. */
    private fun retryWhileStarting(call: () -> Unit) {
        val deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos()
        while (true) {
            try {
                return call()
            } catch (e: S3Exception) {
                if (e.statusCode() != 503 || System.nanoTime() > deadline) throw e
                Thread.sleep(250)
            }
        }
    }
}

/**
 * [IntegrationTest] plus a real object storage and a clock the test moves (`TestClockConfig`), for the suites that send
 * files. The signatures of the storage urls use the system time, not this clock.
 */
@TestPropertySource(
    properties = [
        "forum.rate-limit.post.capacity=1000000",
        "forum.rate-limit.comment.capacity=1000000",
        "forum.rate-limit.vote.capacity=1000000",
        "forum.rate-limit.report.capacity=1000000",
        "forum.rate-limit.upload.capacity=1000000",
        "forum.rate-limit.export.capacity=1000000",
    ],
)
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig::class, StorageTestConfig::class, TestClockConfig::class, RecordingEmailConfig::class)
annotation class StorageIntegrationTest

/** The whole application on a real port, with Postgres and the object storage, for what only a real server answers. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = ["forum.docs.enabled=true"])
@Import(PostgresTestConfig::class, StorageTestConfig::class, RecordingEmailConfig::class, TestJwtConfig::class)
annotation class ServerIntegrationTest
