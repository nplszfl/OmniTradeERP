package com.crossborder.inventoryprediction.repository;

import com.crossborder.inventoryprediction.entity.InventoryTurnover;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 库存周转率 Repository
 *
 * <p>📌 **2026-12-03 新增**（配合补写路径）。
 * 📌 表上有唯一键 {@code uk_product_period (product_id, start_date, end_date)}
 * → 同一产品同一统计区间只能有一行 → 重跑必须**更新**而不是插入
 * （否则唯一键冲突 / 同一区间堆出多行不同数字）。
 * </p>
 */
@Repository
public interface InventoryTurnoverRepository extends JpaRepository<InventoryTurnover, Long> {

    /** 某产品某统计区间的周转率（唯一键 uk_product_period） */
    Optional<InventoryTurnover> findByProductIdAndStartDateAndEndDate(
            Long productId, LocalDate startDate, LocalDate endDate);

    /** 某产品的全部周转率记录（按区间结束日期倒序 —— 最近的在前） */
    List<InventoryTurnover> findByProductIdOrderByEndDateDesc(Long productId);

    /** 统计区间落在某段范围内的周转率记录 */
    List<InventoryTurnover> findByEndDateGreaterThanEqual(LocalDate endDate);
}
