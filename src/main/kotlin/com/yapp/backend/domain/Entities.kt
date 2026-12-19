package com.yapp.backend.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDateTime

@Entity
@Table(name = "santas")
class Santa(
    @Column(nullable = false) var nickname: String = "",
    @Column(nullable = false) var codename: String = "",
    @Column(nullable = false, length = 10000) var answers: String = "[]",
    @Column(nullable = false, length = 4000) var evaluation: String = "",
    @Column(nullable = false) var fitness: Int = 80,
    @Column(length = 8000) var report: String? = null,
    var referrerId: Long? = null,
    @Column(nullable = false) var promoted: Boolean = false,
    @Column(nullable = false) var createdAt: LocalDateTime = LocalDateTime.now(),
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

// 새 형식(type, message). 구 gifts 테이블의 NOT NULL 컬럼과 충돌하지 않도록 테이블명을 분리했다.
@Entity
@Table(name = "half_gifts")
class Gift(
    @Column(nullable = false) var santaId: Long = 0,
    @Column(nullable = false) var type: String = "mitten",
    @Column(nullable = false, length = 1000) var message: String = "",
    @Column(nullable = false) var seed: Boolean = false,
    @Column(nullable = false) var createdAt: LocalDateTime = LocalDateTime.now(),
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

@Entity
@Table(name = "exchanges")
class Exchange(
    @Column(nullable = false, unique = true) var token: String = "",
    @Column(nullable = false) var fromSantaId: Long = 0,
    @Column(nullable = false) var fromGiftId: Long = 0,
    var friendName: String? = null,
    @Column(length = 1000) var tip: String? = null,
    @Column(length = 1000) var reason: String? = null,
    @Column(length = 4000) var notice: String? = null,
    var toGiftId: Long? = null,
    var toSantaId: Long? = null,
    @Column(length = 1000) var counterTip: String? = null,
    @Column(length = 4000) var counterNotice: String? = null,
    @Column(nullable = false) var completed: Boolean = false,
    var completedName: String? = null,
    @Column(length = 4000) var completedStory: String? = null,
    @Column(nullable = false) var createdAt: LocalDateTime = LocalDateTime.now(),
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

@Entity
@Table(name = "donations")
class Donation(
    @Column(nullable = false) var santaId: Long = 0,
    @Column(nullable = false) var item: String = "",
    @Column(nullable = false) var amount: Int = 0,
    @Column(nullable = false) var createdAt: LocalDateTime = LocalDateTime.now(),
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

@Entity
@Table(name = "statues")
class Statue(
    @Column(nullable = false) var santaId: Long = 0,
    @Column(nullable = false, length = 2000) var epitaph: String = "",
    @Column(nullable = false) var tier: String = "눈사람",
    @Column(nullable = false) var createdAt: LocalDateTime = LocalDateTime.now(),
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

object GiftTypes {
    val NAMES: Map<String, String> = linkedMapOf(
        "mitten" to "벙어리장갑 한 짝",
        "bungeoppang" to "붕어빵 반 마리",
        "sock" to "수면양말 한 짝",
        "ssangssangbar" to "쌍쌍바 반쪽",
    )
}
