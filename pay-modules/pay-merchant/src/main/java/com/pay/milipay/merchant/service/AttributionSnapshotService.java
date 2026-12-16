package com.pay.milipay.merchant.service;

import com.pay.milipay.contracts.attribution.AttributionSnapshotApi;
import java.util.Optional;

public interface AttributionSnapshotService extends AttributionSnapshotApi {

    public Optional<Snapshot> resolve(Query query);
}
