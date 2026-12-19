package com.yapp.backend.domain

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface SantaRepository : JpaRepository<Santa, Long>

interface GiftRepository : JpaRepository<Gift, Long> {
    fun findBySeedTrueOrderByIdAsc(): List<Gift>
    fun countBySeedTrue(): Long
}

interface ExchangeRepository : JpaRepository<Exchange, Long> {
    fun findByToken(token: String): Exchange?
    fun existsByToken(token: String): Boolean
    fun countByCompletedTrue(): Long
    fun countByFromSantaIdAndCompletedTrue(fromSantaId: Long): Long
    fun findTop30ByCompletedTrueOrderByIdDesc(): List<Exchange>

    @Query("select e from Exchange e where e.completed = true and (e.fromSantaId = :santaId or e.toSantaId = :santaId) order by e.id desc")
    fun findCompletedBySanta(@Param("santaId") santaId: Long): List<Exchange>
}

interface DonationRepository : JpaRepository<Donation, Long>

interface StatueRepository : JpaRepository<Statue, Long> {
    fun findTop60ByOrderByIdDesc(): List<Statue>
    fun findFirstBySantaIdOrderByIdDesc(santaId: Long): Statue?
}
