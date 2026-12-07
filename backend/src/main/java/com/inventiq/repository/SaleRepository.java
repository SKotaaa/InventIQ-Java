package com.inventiq.repository;

import com.inventiq.entity.Sale;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleRepository extends JpaRepository<Sale, String> {
    List<Sale> findAllByUser_IdOrderByCreatedAtAsc(String userId);
    void deleteAllByUser_Id(String userId);
}
