package com.example.demo;

import com.example.demo.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 컨텍스트 기동 검증: 빈 구성, 설정 플레이스홀더, Flyway 마이그레이션, 엔티티-스키마 일치(ddl-auto: validate),
 * @Query(JPQL) 문법이 모두 기동 시점에 검증된다. 이 클래스가 통과하면 앱이 정상적으로 뜬다는 뜻이다.
 */
class DemoApplicationTests extends IntegrationTestBase {

	@Autowired
	private StringRedisTemplate redisTemplate;

	@Test
	void contextLoads() {
	}

	@Test
	void redisConnection() {
		redisTemplate.opsForValue().set("key", "value");

		assertThat(redisTemplate.opsForValue().get("key")).isEqualTo("value");
	}
}
