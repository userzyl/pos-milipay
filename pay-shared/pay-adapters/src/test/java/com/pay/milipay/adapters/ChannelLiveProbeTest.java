package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.adapters.alipay.AlipayAdapter;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * 真实渠道只读探测（不产生支付）。默认跳过，本地凭据齐全时用
 * PAY_CHANNEL_PROBE=1 运行；输出只含 HTTP 状态与业务码，不含密钥。
 */
@EnabledIfEnvironmentVariable(named = "PAY_CHANNEL_PROBE", matches = "1")
class ChannelLiveProbeTest {

    @Test
    void wxpay_api_v3_probe() throws Exception {
        WxPayAdapter adapter = new WxPayAdapter(new WxPayAdapter.Config(
                WxPayAdapter.Mode.PROD,
                Files.readString(Path.of(System.getenv("WX_APPID_FILE"))).trim(),
                Files.readString(Path.of(System.getenv("WX_MCHID_FILE"))).trim(),
                System.getenv("WX_SERIAL"),
                Files.readString(Path.of(System.getenv("WX_KEY_FILE"))).trim(),
                null, "https://api.mch.weixin.qq.com"));
        String result = adapter.probe();
        System.out.println("WXPROBE " + result);
        assertThat(result).isNotBlank();
    }

    @Test
    void alipay_probe() throws Exception {
        AlipayAdapter adapter = new AlipayAdapter(new AlipayAdapter.Config(
                AlipayAdapter.Mode.PROD,
                Files.readString(Path.of(System.getenv("ALI_APPID_FILE"))).trim(),
                Files.readString(Path.of(System.getenv("ALI_KEY_FILE"))).trim(),
                Files.readString(Path.of(System.getenv("ALI_PUBLIC_FILE"))).trim(),
                System.getenv("ALI_GATEWAY")));
        String result = adapter.probe();
        System.out.println("ALIPROBE " + result);
        assertThat(result).isNotBlank();
    }
}
