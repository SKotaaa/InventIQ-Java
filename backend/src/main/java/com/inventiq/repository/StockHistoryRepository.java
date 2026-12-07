package com.inventiq.repository;

import com.inventiq.entity.StockHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockHistoryRepository extends JpaRepository<StockHistory, String> {
    List<StockHistory> findAllByProduct_IdAndUser_IdOrderByRecordedAtDesc(String productId, String userId);
}
