package com.sodepa.erp.share;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Mapstruct mapper for Maker-Checker records.
 */
@Mapper(componentModel = "spring")
public interface MakerCheckerMapper {

    @Mapping(target = "doublonSignale",
            expression = "java(com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse.depuis(entity))")
    MakerCheckerSmartOutput toSmartDTO(MakerCheckerRequestEntity entity);

    @Mapping(target = "maker", ignore = true)
    @Mapping(target = "checker", ignore = true)
    @Mapping(target = "doublonSignale",
            expression = "java(com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse.depuis(entity))")
    MakerCheckerOutput toDTO(MakerCheckerRequestEntity entity);
}