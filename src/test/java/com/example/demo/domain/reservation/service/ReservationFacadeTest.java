package com.example.demo.domain.reservation.service;

import com.example.demo.domain.reservation.domain.Reservation;
import com.example.demo.domain.reservation.domain.ReservationStatus;
import com.example.demo.domain.reservation.dto.ReservationCreateRequest;
import com.example.demo.domain.reservation.dto.ReservationCreateResponse;
import com.example.demo.domain.reservation.repository.ReservationRepository;
import com.example.demo.domain.store.domain.Store;
import com.example.demo.domain.user.domain.User;
import com.example.demo.global.exception.BusinessException;
import com.example.demo.global.exception.ErrorCode;
import com.example.demo.support.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 예약 생성 동시성 통합 테스트.
 * 중복 배정 방지는 reservations.active_slot_key 유니크 인덱스(V2 마이그레이션)에 의존하므로 실제 MySQL로 검증한다.
 * 데이터는 매 테스트마다 직접 생성하고, 정리는 IntegrationTestBase가 담당한다.
 */
class ReservationFacadeTest extends IntegrationTestBase {

    private static final int TABLE_COUNT_FOR_TWO = 20;   // 2인 예약 가능 테이블: 2인석 10 + 4인석(2~4명) 10

    @Autowired
    private ReservationFacade reservationFacade;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ReservationRepository reservationRepository;

    private User user;
    private Store store;
    private LocalDateTime slot;

    @BeforeEach
    void setUp() {
        store = fixture.createOpenStoreWithDefaults(fixture.createOwner());
        user = fixture.createUser();
        // 항상 미래 시각이면서 운영 시간(12:00~21:00, 30분 간격)에 맞는 슬롯
        slot = LocalDateTime.of(LocalDate.now().plusDays(7), LocalTime.of(12, 0));
    }

    @Test
    void reserve_concurrentRequests_noDuplicateReservation() throws InterruptedException {
        int threadCount = 100;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch endLatch = new CountDownLatch(threadCount);
        ReservationCreateRequest dto = new ReservationCreateRequest("테스트", 2, slot);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    reservationFacade.reserve(user, store.getId(), dto);
                } catch (Exception ignored) {
                } finally {
                    endLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        endLatch.await();
        executor.shutdown();

        List<Reservation> reservations = reservationRepository.findByStoreIdAndTargetDateTime(store.getId(), slot);

        assertThat(reservations).hasSize(TABLE_COUNT_FOR_TWO);

        long distinct = reservations.stream()
                .map(r -> r.getStoreTable().getId())
                .distinct()
                .count();
        assertThat(reservations.size()).isEqualTo(distinct);
    }

    @Test
    void reserve_afterCancellation_sameSlotCanBeReservedAgain() {
        ReservationCreateRequest dto = new ReservationCreateRequest("테스트", 2, slot);

        ReservationCreateResponse first = reservationFacade.reserve(user, store.getId(), dto);
        reservationService.cancelReservation(user.getId(), first.id());

        ReservationCreateResponse second = reservationFacade.reserve(user, store.getId(), dto);

        assertThat(second.id()).isNotEqualTo(first.id());
        List<Reservation> reservations = reservationRepository.findByStoreIdAndTargetDateTime(store.getId(), slot);
        assertThat(reservations).hasSize(2);
        assertThat(reservations.stream().filter(r -> r.getStatus() == ReservationStatus.CONFIRMED).count())
                .isEqualTo(1);
    }

    @Test
    void reserve_afterAllTablesBooked_throwsReservationFullTime() {
        ReservationCreateRequest dto = new ReservationCreateRequest("테스트", 2, slot);

        for (int i = 0; i < TABLE_COUNT_FOR_TWO; i++) {
            reservationFacade.reserve(user, store.getId(), dto);
        }

        assertThatThrownBy(() -> reservationFacade.reserve(user, store.getId(), dto))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.RESERVATION_FULL_TIME);
    }
}
