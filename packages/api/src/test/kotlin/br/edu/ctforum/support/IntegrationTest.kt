package br.edu.ctforum.support

import org.hibernate.cfg.StatisticsSettings
import org.hibernate.stat.spi.StatisticsFactory
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.context.TestPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer

@TestConfiguration(proxyBeanMethods = false)
class PostgresTestConfig {
    @Bean
    @ServiceConnection
    fun postgres(): PostgreSQLContainer = PostgreSQLContainer("postgres:18-alpine")

    @Bean
    fun requestStatistics() =
        HibernatePropertiesCustomizer { it[StatisticsSettings.STATS_BUILDER] = StatisticsFactory(::RequestStatistics) }
}

/**
 * Full application context against a real Postgres from Testcontainers (no docker compose needed). The rate limits are
 * lifted here so the suites that write a lot do not trip them; `RateLimitedIntegrationTest` keeps the real values.
 */
@TestPropertySource(
    properties = [
        "forum.docs.enabled=true",
        "forum.rate-limit.post.capacity=1000000",
        "forum.rate-limit.comment.capacity=1000000",
        "forum.rate-limit.vote.capacity=1000000",
        "forum.rate-limit.report.capacity=1000000",
        "forum.rate-limit.upload.capacity=1000000",
        "forum.rate-limit.export.capacity=1000000",
        "forum.rate-limit.read.capacity=1000000",
        "forum.rate-limit.search.capacity=1000000",
    ],
)
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig::class, RecordingEmailConfig::class)
annotation class IntegrationTest

/** Like [IntegrationTest] but with the production rate limits and a clock the test moves (`TestClockConfig`). */
@TestPropertySource(properties = ["forum.docs.enabled=true"])
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig::class, TestClockConfig::class, RecordingEmailConfig::class)
annotation class RateLimitedIntegrationTest
