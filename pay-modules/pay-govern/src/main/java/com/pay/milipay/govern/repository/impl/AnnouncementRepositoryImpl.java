package com.pay.milipay.govern.repository.impl;

import com.pay.milipay.govern.mapper.AnnouncementMapper;
import com.pay.milipay.govern.repository.AnnouncementRepository;
import com.pay.milipay.govern.repository.model.AnnouncementPO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class AnnouncementRepositoryImpl extends AbstractRepository<AnnouncementPO, AnnouncementMapper>
        implements AnnouncementRepository {

    public AnnouncementRepositoryImpl(AnnouncementMapper mapper) {
        super(mapper);
    }
}
