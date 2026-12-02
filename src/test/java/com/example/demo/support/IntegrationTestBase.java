package com.example.demo.support;

import com.example.demo.global.infra.kakao.KakaoLocalClient;
import com.example.demo.global.infra.vworld.VWorldClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mysql.MySQLContainer;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * 통합 테스트(외부 자원 필요) 베이스 클래스.
 * <p>
 * 상속하면 다음을 한 번에 물려받는다.
 * <ul>
 *   <li>{@code @Tag("integration")} → ./gradlew integrationTest 로 실행 (./gradlew test 에서는 제외)</li>
 *   <li>{@code @ActiveProfiles("test")} → application-test.yml 사용, .env·dev DB에 접근하지 않음</li>
 *   <li>싱글톤 MySQL·Redis 컨테이너 (JVM당 한 번 기동, 모든 통합 테스트가 공유)</li>
 *   <li>외부 API 클라이언트 Mock (테스트별 동작은 given(...)으로 지정)</li>
 *   <li>매 테스트 후 DB·Redis 정리 → 모든 테스트는 빈 DB에서 시작</li>
 * </ul>
 * Spring 컨텍스트 재사용을 위해 개별 테스트 클래스에 @MockitoBean / @TestPropertySource / @DirtiesContext 를
 * 추가하지 않는다. 공통으로 필요하면 이 클래스에 추가한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("integration")
@Import(TestFixture.class)
public abstract class IntegrationTestBase {

    // 운영(docker-compose.yml)과 같은 버전
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8.10").withExposedPorts(6379);

    static {
        // 싱글톤: @Container(클래스마다 시작·종료) 대신 직접 한 번만 시작. 종료는 JVM 종료 시 Testcontainers가 처리.
        MYSQL.start();
        REDIS.start();
    }

    // 외부 API는 통합 테스트에서 실제로 호출하지 않는다. 새 외부 클라이언트를 추가하면 여기에도 등록한다.
    @MockitoBean
    protected KakaoLocalClient kakaoLocalClient;

    @MockitoBean
    protected VWorldClient vWorldClient;

    @Autowired
    protected TestFixture fixture;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private RedisConnectionFactory redisConnectionFactory;

    @AfterEach
    void cleanUpDatabaseAndRedis() throws SQLException {
        assertConnectedToTestContainer();

        List<String> tables = jdbcTemplate.queryForList(
                "select table_name from information_schema.tables " +
                "where table_schema = database() and table_type = 'BASE TABLE' " +
                "and table_name <> 'flyway_schema_history'",
                String.class);

        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        try {
            tables.forEach(table -> jdbcTemplate.execute("TRUNCATE TABLE `" + table + "`"));
        } finally {
            jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");
        }

        try (RedisConnection connection = redisConnectionFactory.getConnection()) {
            connection.serverCommands().flushAll();
        }
    }

    // 설정 실수로 dev/운영 DB에 붙었을 때 TRUNCATE가 실행되는 사고를 막는다.
    private void assertConnectedToTestContainer() throws SQLException {
        String expected = MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306);
        try (Connection connection = dataSource.getConnection()) {
            String url = connection.getMetaData().getURL();
            if (url == null || !url.contains(expected)) {
                throw new IllegalStateException("테스트 컨테이너가 아닌 DB에서 정리를 시도했습니다: " + url);
            }
        }
    }
}
