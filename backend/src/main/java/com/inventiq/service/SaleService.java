package com.inventiq.service;

import com.inventiq.dto.SaleDto;
import com.inventiq.dto.SaleRequest;
import com.inventiq.entity.Product;
import com.inventiq.entity.Sale;
import com.inventiq.entity.User;
import com.inventiq.exception.ResourceNotFoundException;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.ProductRepository;
import com.inventiq.repository.SaleRepository;
import com.inventiq.repository.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SaleService {

    private final SaleRepository saleRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final EntityMapper mapper;

    public SaleService(
            SaleRepository saleRepository,
            UserRepository userRepository,
            ProductRepository productRepository,
            EntityMapper mapper) {
        this.saleRepository = saleRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<SaleDto> getSales(String userId) {
        return saleRepository.findAllByUser_IdOrderByCreatedAtAsc(userId)
                .stream()
                .map(mapper::toSaleDto)
                .toList();
    }

    @Transactional
    public SaleDto createSale(String userId, SaleRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Product product = null;
        if (request.productId() != null && !request.productId().isBlank()) {
            product = productRepository.findByIdAndUser_Id(request.productId(), userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Referenced product not found"));
        }

        Sale sale = new Sale();
        sale.setUser(user);
        sale.setProduct(product);
        sale.setDate(request.date().trim());
        sale.setActual(request.actual());
        sale.setPredicted(request.predicted());

        return mapper.toSaleDto(saleRepository.save(sale));
    }
}
