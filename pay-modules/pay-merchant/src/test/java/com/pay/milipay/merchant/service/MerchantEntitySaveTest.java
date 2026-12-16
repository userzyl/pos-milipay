package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.StoreRepository;
import com.pay.milipay.merchant.repository.model.StorePO;
import com.pay.milipay.merchant.service.impl.MerchantEntityServiceImpl;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** B4B-P1-2/P2-8：entity save 必须 tenant+id 校验，且按白名单收敛。 */
class MerchantEntitySaveTest {

    private final StoreRepository storeRepository = mock(StoreRepository.class);
    private final MerchantEntityService service = new MerchantEntityServiceImpl(new ObjectMapper(),
            null, null, null, null, null, null, null, null, null, null, null,
            storeRepository, null, null, null, null, null, null, null, null, null, null);

    @Test
    void crossTenantUpdateIsSameShape404AndDoesNotUpdate() {
        when(storeRepository.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.save("store", Map.of("id", 9, "storeName", "x"), "t1"))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("70300002"));
        verify(storeRepository, never()).updateById(any());
    }

    @Test
    void sensitive_entity_cannot_be_written_via_generic_crud() {
        assertThatThrownBy(() -> service.save("rate_version", Map.of("rateBp", 1), "t1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("专用接口");
        verify(storeRepository, never()).insert(any());
    }

    @Test
    void updateLoadsByTenantAndDropsSensitiveFields() {
        StorePO existing = new StorePO();
        existing.id = 9L;
        existing.tenantId = "t1";
        existing.storeName = "旧名";
        existing.status = "ACTIVE";
        when(storeRepository.selectOne(any())).thenReturn(existing);

        Object result = service.save("store", Map.of(
                "id", 9, "storeName", "新名", "status", "CLEARED", "mchNo", "EVIL"), "t1");

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(storeRepository).selectOne(query.capture());
        assertThat(query.getValue().getSqlSegment()).contains("id", "tenant_id", "FOR UPDATE");
        ArgumentCaptor<StorePO> update = ArgumentCaptor.forClass(StorePO.class);
        verify(storeRepository).update(update.capture(), org.mockito.ArgumentMatchers.any());
        StorePO saved = update.getValue();
        assertThat(saved.storeName).isEqualTo("新名");
        assertThat(saved.status).isNull();   // status 只能走专用动作
        assertThat(saved.mchNo).isNull();    // mchNo 不接受客户端
        assertThat(((StorePO) result).tenantId).isEqualTo("t1");
    }

    @Test
    void writeMethodsBindTenantTransactionManager() throws Exception {
        java.lang.reflect.Method[] methods = {
                MerchantEntityServiceImpl.class.getMethod("save", String.class, Map.class, String.class),
                MerchantEntityServiceImpl.class.getMethod("updateStatus", String.class, Object.class, String.class, String.class),
                MerchantEntityServiceImpl.class.getMethod("unbindTerminal", Object.class, String.class),
                MerchantEntityServiceImpl.class.getMethod("updateAppStatus", String.class, String.class, String.class)
        };
        for (java.lang.reflect.Method method : methods) {
            org.springframework.transaction.annotation.Transactional tx = method.getAnnotation(
                    org.springframework.transaction.annotation.Transactional.class);
            assertThat(tx).isNotNull();
            assertThat(tx.transactionManager()).isEqualTo("tenantTransactionManager");
        }
    }

    @Test
    void createForcesTenantAndMchNo() {
        service.save("store", Map.of("storeNo", "S1", "storeName", "新店"), "t1");

        ArgumentCaptor<Object> insert = ArgumentCaptor.forClass(Object.class);
        verify(storeRepository).insert((StorePO) insert.capture());
        StorePO saved = (StorePO) insert.getValue();
        assertThat(saved.tenantId).isEqualTo("t1");
        assertThat(saved.mchNo).isEqualTo("t1");
    }
}
