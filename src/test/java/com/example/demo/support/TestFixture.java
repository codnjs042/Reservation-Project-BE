package com.example.demo.support;

import com.example.demo.domain.schedule.domain.Schedule;
import com.example.demo.domain.schedule.domain.ScheduleStatus;
import com.example.demo.domain.schedule.repository.ScheduleRepository;
import com.example.demo.domain.store.domain.Store;
import com.example.demo.domain.store.domain.StoreCategory;
import com.example.demo.domain.store.domain.StoreStatus;
import com.example.demo.domain.store.repository.StoreRepository;
import com.example.demo.domain.storeTable.domain.StoreTable;
import com.example.demo.domain.storeTable.domain.StoreTableStatus;
import com.example.demo.domain.storeTable.repository.StoreTableRepository;
import com.example.demo.domain.user.domain.User;
import com.example.demo.domain.user.domain.UserLoginType;
import com.example.demo.domain.user.domain.UserRole;
import com.example.demo.domain.user.domain.UserStatus;
import com.example.demo.domain.user.repository.UserRepository;
import org.springframework.boot.test.context.TestComponent;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 통합 테스트용 데이터 생성 도우미.
 * <p>
 * - Service가 아니라 Repository로 직접 저장한다 (외부 API 호출·부수 효과 없이 전제 조건만 깐다).
 * - 대신 Service 검증을 거치지 않으므로, 실제 규칙상 가능한 상태만 만들도록 작성한다.
 *   (예: OPEN 가게는 스케줄·테이블이 모두 있어야 한다 → createOpenStoreWithDefaults 참고)
 * - 필요한 메서드는 테스트를 쓰면서 그때그때 추가한다.
 */
@TestComponent
public class TestFixture {

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final ScheduleRepository scheduleRepository;
    private final StoreTableRepository storeTableRepository;

    public TestFixture(UserRepository userRepository, StoreRepository storeRepository,
                       ScheduleRepository scheduleRepository, StoreTableRepository storeTableRepository) {
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.scheduleRepository = scheduleRepository;
        this.storeTableRepository = storeTableRepository;
    }

    public User createUser() {
        return createUser(UserRole.USER);
    }

    public User createOwner() {
        return createUser(UserRole.OWNER);
    }

    public User createUser(UserRole role) {
        int seq = SEQUENCE.incrementAndGet();
        return userRepository.save(User.builder()
                .username("user" + seq + "@test.com")
                .nickname("user" + seq)
                .password("password")
                .loginType(UserLoginType.LOCAL)
                .role(role)
                .status(UserStatus.ACTIVE)
                .build());
    }

    public Store createStore(User owner, StoreStatus status) {
        int seq = SEQUENCE.incrementAndGet();
        return storeRepository.save(Store.builder()
                .name("테스트가게" + seq)
                .category(StoreCategory.KOREAN)
                .address("서울특별시 중구 세종대로 110")
                .zipCode("04524")
                .sigunguCode("11140")
                .latitude(37.5663)
                .longitude(126.9779)
                .phone("0212345678")
                .owner(owner)
                .ownerName("점주")
                .businessNumber(String.format("%010d", seq))
                .status(status)
                .build());
    }

    /** 모든 요일에 같은 운영 시간표를 등록한다. */
    public void createSchedulesForAllDays(Store store, LocalTime start, LocalTime end, int intervalMinute) {
        for (DayOfWeek day : DayOfWeek.values()) {
            scheduleRepository.save(Schedule.builder()
                    .store(store)
                    .dayOfWeek(day)
                    .startTime(start)
                    .endTime(end)
                    .intervalMinute(intervalMinute)
                    .status(ScheduleStatus.ACTIVE)
                    .build());
        }
    }

    public void createTables(Store store, String tableName, int minCapacity, int maxCapacity, int count) {
        for (int i = 0; i < count; i++) {
            storeTableRepository.save(StoreTable.builder()
                    .store(store)
                    .tableName(tableName)
                    .minCapacity(minCapacity)
                    .maxCapacity(maxCapacity)
                    .status(StoreTableStatus.ACTIVE)
                    .build());
        }
    }

    /**
     * 예약 가능한 OPEN 가게: 모든 요일 12:00~21:00(30분 간격) + 2인석(1~2명) 10개 + 4인석(2~4명) 10개.
     * (운영 시딩 데이터인 AdminInitializer와 같은 구성)
     */
    public Store createOpenStoreWithDefaults(User owner) {
        Store store = createStore(owner, StoreStatus.OPEN);
        createSchedulesForAllDays(store, LocalTime.of(12, 0), LocalTime.of(21, 0), 30);
        createTables(store, "2인석", 1, 2, 10);
        createTables(store, "4인석", 2, 4, 10);
        return store;
    }
}
