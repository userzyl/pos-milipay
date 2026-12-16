package com.pay.milipay.merchant.service;

import com.pay.milipay.merchant.repository.model.*;
import com.pay.milipay.merchant.repository.*;
import java.util.List;
import java.util.Map;

public interface MerchantEntityService {

    public List<String> supportedTypes();
    public List<?> list(String type, String tenantId);
    public Object save(String type, Map<String, Object> body, String tenantId);
    public Object updateStatus(String type, Object id, String tenantId, String status);
    public Object updateAppStatus(String tenantId, String appId, String status);
    public Object unbindTerminal(Object id, String tenantId);
    public List<Map<String, Object>> listApps(String tenantId);
}
