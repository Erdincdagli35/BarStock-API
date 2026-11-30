package com.bufestock;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.bufestock.health.HealthController;
import com.bufestock.inventory.InventoryController;

@WebMvcTest(controllers = { HealthController.class, InventoryController.class })
class ApiRouteRegistrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JdbcTemplate jdbcTemplate;

    @Test
    void healthRouteIsRegisteredOnceAndResponds() throws Exception {
        when(jdbcTemplate.queryForObject("select current_database()", String.class))
            .thenReturn("bufestock_test");

        mockMvc.perform(get("/api/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.backend").value("UP"))
            .andExpect(jsonPath("$.database").value("UP"));
    }
}
