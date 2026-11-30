package com.bufestock.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class InventoryControllerValidationTest {

    private JdbcTemplate jdbc;
    private InventoryController controller;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        controller = new InventoryController(jdbc);
    }

    @Test
    void rejectsBlankCategoryNameBeforeDatabaseAccess() {
        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.createCategory(new InventoryController.CategoryRequest("  "))
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsMissingProductSkuBeforeDatabaseAccess() {
        var request = new InventoryController.ProductRequest(
            " ", "Gin", null, "ML", BigDecimal.ZERO, BigDecimal.ZERO,
            BigDecimal.ZERO, "WAREHOUSE", null
        );

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.createProduct(request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsUnsupportedProductBaseUnitBeforeDatabaseAccess() {
        var request = new InventoryController.ProductRequest(
            "GIN-001", "Gin", null, "L", BigDecimal.ZERO, BigDecimal.ZERO,
            BigDecimal.ZERO, "WAREHOUSE", null
        );

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.createProduct(request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsZeroQuantitySaleBeforeDatabaseAccess() {
        var request = new InventoryController.SaleRequest(12L, 0, "BAR");

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.sell(request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verifyNoInteractions(jdbc);
    }
}
