package com.pinkkila.api.wallet;

import com.pinkkila.api.customers.CustomerId;
import com.pinkkila.api.customers.CustomerService;
import com.pinkkila.api.shared.security.SecurityConfig;
import com.pinkkila.api.shared.security.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The wallet endpoints' HTTP contract, with the services mocked. {@code CustomerService} is mocked too, for
 * {@code @CurrentCustomer}.
 */
@WebMvcTest(WalletController.class)
@Import(SecurityConfig.class)
@DisplayName("Wallet endpoints")
class WalletControllerTests {

    private static final CustomerId CUSTOMER = CustomerId.generate();

    private static final WalletId WALLET = WalletId.generate();

    private static final WalletEntryResponse BONUS = new WalletEntryResponse(WalletEntryId.generate(), 100,
            WalletEntryType.SIGNUP_BONUS, null, Instant.parse("2026-11-25T10:00:00Z"));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WalletService walletService;

    @MockitoBean
    private CustomerService customerService;

    @BeforeEach
    void signedInCustomerWithWallet() {
        given(customerService.getOrCreate(any(), any())).willReturn(CUSTOMER);
        given(walletService.openWallet(CUSTOMER)).willReturn(WALLET);
    }

    @Test
    @DisplayName("Should open the wallet if needed, then return the balance and the latest entries")
    void wallet_ReturnsBalanceAndEntries() throws Exception {
        given(walletService.findWallet(WALLET)).willReturn(new WalletResponse(100, List.of(BONUS)));

        mockMvc.perform(get("/store/wallet").with(TestTokens.customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100))
                .andExpect(jsonPath("$.entries.length()").value(1))
                .andExpect(jsonPath("$.entries[0].id").value(BONUS.id().toString()))
                .andExpect(jsonPath("$.entries[0].amount").value(100))
                .andExpect(jsonPath("$.entries[0].type").value("SIGNUP_BONUS"))
                .andExpect(jsonPath("$.entries[0].reference").value(nullValue()))
                .andExpect(jsonPath("$.entries[0].createdAt").value("2026-11-25T10:00:00Z"))
                .andExpect(jsonPath("$.entries[0].idempotencyKey").doesNotExist());

        InOrder order = inOrder(walletService);
        order.verify(walletService).openWallet(CUSTOMER);
        order.verify(walletService).findWallet(WALLET);
    }

    @Test
    @DisplayName("Should return the history page by page")
    void entries_ReturnsRequestedPage() throws Exception {
        given(walletService.findEntries(eq(WALLET), any()))
                .willReturn(new PageImpl<>(List.of(BONUS), PageRequest.of(1, 10), 11));

        mockMvc.perform(get("/store/wallet/entries").param("page", "1").param("size", "10")
                        .with(TestTokens.customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("SIGNUP_BONUS"))
                .andExpect(jsonPath("$.page.number").value(1))
                .andExpect(jsonPath("$.page.size").value(10))
                .andExpect(jsonPath("$.page.totalElements").value(11))
                .andExpect(jsonPath("$.page.totalPages").value(2));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(walletService).findEntries(eq(WALLET), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(10);
    }

    @Test
    @DisplayName("Should require a customer token")
    void anonymous_Returns401() throws Exception {
        mockMvc.perform(get("/store/wallet"))
                .andExpect(status().isUnauthorized());
    }

}
