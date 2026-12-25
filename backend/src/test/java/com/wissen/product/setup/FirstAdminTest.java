package com.wissen.product.setup;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.wissen.product.account.AccountRepository;
import com.wissen.product.config.ProductProperties;
import org.junit.jupiter.api.Test;

class FirstAdminTest {

    @Test
    void theAppDoesNotStartWithoutAManagerAndWithoutThePassword() {
        FirstAdmin first = new FirstAdmin(new ProductProperties("manager@example.com", ""),
                new AccountRepository(null) {
                    @Override
                    public boolean hasManager() {
                        return false;
                    }
                }, null);

        assertThatThrownBy(() -> first.run(null)).isInstanceOf(IllegalStateException.class);
    }
}
