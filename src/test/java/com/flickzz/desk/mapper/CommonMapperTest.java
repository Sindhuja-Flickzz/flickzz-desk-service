package com.flickzz.desk.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.flickzz.desk.model.BusinessPartner;
import com.flickzz.desk.model.RequirementMaster;

class CommonMapperTest {

    private final CommonMapper mapper = new CommonMapper();

    @Test
    void mapsBusinessPartnerRequirementIds() {
        BusinessPartner businessPartner = new BusinessPartner();
        businessPartner.setRequirements(List.of(
                RequirementMaster.builder().requirementId(12L).build(),
                RequirementMaster.builder().requirementId(34L).build()));

        assertEquals(List.of(12L, 34L), mapper.toBusinessPartnerVO(businessPartner).getRequirementIds());
    }

    @Test
    void mapsBusinessPartnerWithoutRequirementsToEmptyList() {
        BusinessPartner businessPartner = new BusinessPartner();

        assertEquals(List.of(), mapper.toBusinessPartnerVO(businessPartner).getRequirementIds());
    }
}
