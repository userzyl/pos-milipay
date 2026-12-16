package com.pay.milipay.merchant.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.context.TenantPrincipal;
import com.pay.milipay.merchant.controller.dto.DmChannelConfigView;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.DmChannelConfigRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.repository.model.DmChannelConfigPO;
import com.pay.milipay.merchant.service.DmChannelConfigService;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 直连商户渠道配置服务实现（按渠道多套 + 版本化字段）。
 *
 * <p>渠道专属字段以 `config_json` 存储：微信 V3/V2、支付宝公钥/证书、银联、数币的字段集合各自不同，
 * 后端只做通用校验（渠道白名单、字段名/长度、回调必须 HTTPS）与密钥掩码，不硬编码渠道字段名。</p>
 *
 * <p>密钥识别规则（前后端一致）：字段名含 `secret` / `private_key` / `password` / `pwd` 或以 `_key` 结尾。
 * 读取时这些字段一律只回 `sk_****末4位`；保存时留空表示保持原值。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DmChannelConfigServiceImpl implements DmChannelConfigService {

    private static final Set<String> CHANNEL_CODES = Set.of("WXPAY", "ALIPAY", "UNIONPAY", "DCEP", "OTHER");
    private static final Pattern FIELD_KEY = Pattern.compile("^[a-z][a-z0-9_]{0,39}$");
    private static final int MAX_FIELDS = 40;
    private static final int MAX_VALUE_LENGTH = 4096;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final DmChannelConfigRepository configRepository;
    private final DirectProfileRepository directRepository;

    public DmChannelConfigServiceImpl(DmChannelConfigRepository configRepository,
                                      DirectProfileRepository directRepository) {
        this.configRepository = configRepository;
        this.directRepository = directRepository;
    }

    @Override
    public DmChannelConfigView get(String mchNo) {
        String no = requireMchNo(mchNo);
        TenantContext.set(TenantPrincipal.platform("SYSTEM"));
        try {
            DirectProfilePO direct = requireDirect(no);
            List<DmChannelConfigPO> rows = configRepository.selectList(new Query<DmChannelConfigPO>()
                    .eq("tenant_id", direct.tenantId).eq("mch_no", no).orderByAsc("channel_code"));
            List<DmChannelConfigView.Item> items = new ArrayList<>();
            for (DmChannelConfigPO row : rows) {
                items.add(itemOf(row));
            }
            return new DmChannelConfigView(no, items);
        } finally {
            TenantContext.clear();
        }
    }

    @Override
    public DmChannelConfigView save(SaveCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String mchNo = requireMchNo(command.mchNo());
        String channelCode = requireChannel(command.channelCode());
        String configVersion = command.configVersion() == null ? "" : command.configVersion().trim();
        if (configVersion.isEmpty() || configVersion.length() > 32) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "config_version 必填且不超过 32 字符");
        }
        Map<String, String> incoming = sanitizeConfig(command.config());
        String operator = command.operator() == null || command.operator().isBlank()
                ? "SYSTEM" : command.operator();

        TenantContext.set(TenantPrincipal.platform(operator));
        try {
            DirectProfilePO direct = requireDirect(mchNo);
            DmChannelConfigPO po = find(direct.tenantId, mchNo, channelCode);
            boolean create = po == null;
            Map<String, String> existing = create ? Map.of() : parse(po.configJson);
            Map<String, String> merged = mergeSecrets(existing, incoming);
            String json = write(merged);

            if (create) {
                po = new DmChannelConfigPO();
                po.tenantId = direct.tenantId;
                po.mchNo = mchNo;
                po.channelCode = channelCode;
                po.version = 0;
                po.createdBy = operator;
            }
            po.configVersion = configVersion;
            po.configJson = json;
            po.updatedBy = operator;
            LocalDateTime now = LocalDateTime.now();
            if (create) {
                po.createdAt = now;
                po.updatedAt = now;
                configRepository.insert(po);
            } else {
                po.version = (po.version == null ? 0 : po.version) + 1;
                po.updatedAt = now;
                configRepository.updateById(po);
            }
            return get(mchNo);
        } finally {
            TenantContext.clear();
        }
    }

    @Override
    public void delete(String mchNo, String channelCode, String operator) {
        String no = requireMchNo(mchNo);
        String channel = requireChannel(channelCode);
        TenantContext.set(TenantPrincipal.platform(
                operator == null || operator.isBlank() ? "SYSTEM" : operator));
        try {
            DirectProfilePO direct = requireDirect(no);
            DmChannelConfigPO po = find(direct.tenantId, no, channel);
            if (po != null) {
                configRepository.deleteById(po.id);
            }
        } finally {
            TenantContext.clear();
        }
    }

    private String requireMchNo(String mchNo) {
        if (mchNo == null || mchNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "mch_no 为必填参数");
        }
        return mchNo.trim();
    }

    private String requireChannel(String channelCode) {
        String code = channelCode == null ? "" : channelCode.trim().toUpperCase();
        if (!CHANNEL_CODES.contains(code)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "channel_code 仅支持 WXPAY / ALIPAY / UNIONPAY / DCEP / OTHER");
        }
        return code;
    }

    private DirectProfilePO requireDirect(String mchNo) {
        DirectProfilePO direct = directRepository.selectOne(new Query<DirectProfilePO>()
                .eq("mch_no", mchNo).last("LIMIT 1"));
        if (direct == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "直连商户不存在");
        }
        return direct;
    }

    private DmChannelConfigPO find(String tenantId, String mchNo, String channelCode) {
        return configRepository.selectOne(new Query<DmChannelConfigPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .eq("channel_code", channelCode).last("LIMIT 1"));
    }

    /** 字段名/长度/HTTPS 校验；只保留字符串值，去首尾空白。 */
    private Map<String, String> sanitizeConfig(Map<String, String> config) {
        if (config == null || config.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "config 不能为空");
        }
        if (config.size() > MAX_FIELDS) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "config 字段过多（上限 40 个）");
        }
        Map<String, String> clean = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : config.entrySet()) {
            String key = entry.getKey();
            if (key == null || !FIELD_KEY.matcher(key).matches()) {
                throw new BizException(CommonErrorCode.PARAM_INVALID, "非法的配置字段名：" + key);
            }
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            if (value.length() > MAX_VALUE_LENGTH) {
                throw new BizException(CommonErrorCode.PARAM_INVALID, "配置字段过长：" + key);
            }
            if (key.contains("notify") && !value.isEmpty() && !value.startsWith("https://")) {
                throw new BizException(CommonErrorCode.PARAM_INVALID, "回调地址必须以 https:// 开头");
            }
            clean.put(key, value);
        }
        return clean;
    }

    /** 密钥字段留空 = 保持原值；非密钥字段按入参覆盖。 */
    private Map<String, String> mergeSecrets(Map<String, String> existing, Map<String, String> incoming) {
        Map<String, String> merged = new LinkedHashMap<>(incoming);
        for (Map.Entry<String, String> entry : incoming.entrySet()) {
            if (isSecretKey(entry.getKey()) && entry.getValue().isEmpty()) {
                String old = existing.get(entry.getKey());
                if (old != null && !old.isEmpty()) {
                    merged.put(entry.getKey(), old);
                }
            }
        }
        return merged;
    }

    private DmChannelConfigView.Item itemOf(DmChannelConfigPO po) {
        Map<String, String> stored = parse(po.configJson);
        Map<String, String> view = new LinkedHashMap<>();
        boolean hasPlain = false;
        boolean hasSecret = false;
        for (Map.Entry<String, String> entry : stored.entrySet()) {
            String value = entry.getValue() == null ? "" : entry.getValue();
            if (isSecretKey(entry.getKey())) {
                if (!value.isBlank()) {
                    hasSecret = true;
                }
                view.put(entry.getKey(), mask(value));
            } else {
                if (!value.isBlank()) {
                    hasPlain = true;
                }
                view.put(entry.getKey(), value);
            }
        }
        return new DmChannelConfigView.Item(
                po.channelCode,
                po.configVersion == null ? "" : po.configVersion,
                view,
                hasPlain && hasSecret,
                po.updatedAt == null ? "" : po.updatedAt.format(TIME_FORMAT));
    }

    static boolean isSecretKey(String key) {
        if (key == null) {
            return false;
        }
        String lower = key.toLowerCase();
        return lower.contains("secret") || lower.contains("private_key")
                || lower.contains("password") || lower.contains("pwd") || lower.endsWith("_key");
    }

    /** 密钥掩码：永不回显明文；空值返回空串，短密钥整体打码。 */
    static String mask(String secret) {
        if (secret == null || secret.isBlank()) {
            return "";
        }
        String trimmed = secret.trim();
        if (trimmed.length() <= 4) {
            return "sk_****";
        }
        return "sk_****" + trimmed.substring(trimmed.length() - 4);
    }

    private static Map<String, String> parse(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, String> map = MAPPER.readValue(json, new TypeReference<LinkedHashMap<String, String>>() {
            });
            return map == null ? new LinkedHashMap<>() : map;
        } catch (Exception ignored) {
            return new LinkedHashMap<>();
        }
    }

    private static String write(Map<String, String> config) {
        try {
            return MAPPER.writeValueAsString(config);
        } catch (Exception e) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "配置序列化失败");
        }
    }
}
