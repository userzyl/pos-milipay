package com.pay.milipay.channel.service;

import com.pay.milipay.channel.repository.CostVersionRepository;
import com.pay.milipay.channel.repository.SourceAppidRepository;
import com.pay.milipay.channel.repository.SourceCapacityRepository;
import com.pay.milipay.channel.repository.SourceHealthRepository;
import com.pay.milipay.channel.repository.SourceParamRepository;
import com.pay.milipay.channel.repository.SourceSceneRepository;
import com.pay.milipay.channel.repository.model.SourceParamPO;
import com.pay.milipay.channel.service.impl.SourceTabServiceImpl;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.crypto.SecretCipher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

class SourceTabServiceParamTest {

    private final SourceParamRepository paramMapper = mock(SourceParamRepository.class);
    private final SecretCipher cipher = mock(SecretCipher.class);

    private SourceTabService service(ObjectProvider<SecretCipher> provider) {
        return new SourceTabServiceImpl(mock(SourceCapacityRepository.class),
                mock(SourceSceneRepository.class), mock(SourceAppidRepository.class),
                paramMapper, mock(SourceHealthRepository.class), mock(CostVersionRepository.class),
                provider, mock(com.pay.milipay.channel.service.ChannelQueryService.class),
                mock(com.pay.milipay.channel.repository.SourceRepository.class));
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<SecretCipher> cipherProvider() {
        ObjectProvider<SecretCipher> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(cipher);
        return provider;
    }

    @Test
    void save_param_encrypts_plaintext_and_stores_only_cipher() {
        when(paramMapper.selectOne(any())).thenReturn(null);
        when(cipher.encrypt("SP1", "plain-key")).thenReturn("cipher-key");
        when(cipher.encrypt("SP1", "cert-body")).thenReturn("cipher-cert");

        service(cipherProvider()).saveParam(new SourceTabService.ParamCommand(
                null, "S1", "SP1", "M1", "plain-key", "cert-body",
                null, null, 3000, 0, "v1"));

        ArgumentCaptor<SourceParamPO> captor = ArgumentCaptor.forClass(SourceParamPO.class);
        verify(paramMapper).insert(captor.capture());
        assertThat(captor.getValue().keyCipher).isEqualTo("cipher-key");
        assertThat(captor.getValue().certCipher).isEqualTo("cipher-cert");
        assertThat(captor.getValue().keyTail).isEqualTo("-key");
    }

    @SuppressWarnings("unchecked")
    @Test
    void save_param_fails_closed_when_cipher_unavailable() {
        ObjectProvider<SecretCipher> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);

        assertThatThrownBy(() -> service(provider).saveParam(new SourceTabService.ParamCommand(
                null, "S1", "SP1", "M1", "plain-key", null,
                null, null, 3000, 0, "v1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("加密服务不可用");
    }
}
