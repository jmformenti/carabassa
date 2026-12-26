package org.atypical.carabassa.restapi.controller.impl;

import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.service.TagInfoService;
import org.atypical.carabassa.restapi.controller.TagInfoController;
import org.atypical.carabassa.restapi.representation.assembler.TagInfoModelAssembler;
import org.atypical.carabassa.restapi.representation.mapper.TagInfoMapper;
import org.atypical.carabassa.restapi.representation.model.IdRepresentation;
import org.atypical.carabassa.restapi.representation.model.TagInfoEditableRepresentation;
import org.atypical.carabassa.restapi.representation.model.TagInfoEntityRepresentation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedResourcesAssembler;
import org.springframework.hateoas.PagedModel;
import org.springframework.stereotype.Component;

@Component
public class TagInfoControllerImpl implements TagInfoController {

    @Autowired
    private TagInfoService tagInfoService;

    @Autowired
    private TagInfoMapper tagInfoMapper;

    @Autowired
    private TagInfoModelAssembler tagInfoModelAssembler;

    @Autowired
    private PagedResourcesAssembler<TagInfo> tagInfoPagedResourcesAssembler;

    @Override
    public IdRepresentation create(TagInfoEditableRepresentation tagInfoRepresentation) {
        TagInfo tagInfo = tagInfoService.create(tagInfoMapper.toEntity(tagInfoRepresentation));
        return new IdRepresentation(tagInfo.getId());
    }

    @Override
    public PagedModel<TagInfoEntityRepresentation> findAll(Pageable pageable) {
        Page<TagInfo> page = tagInfoService.findAll(pageable);
        return tagInfoPagedResourcesAssembler.toModel(page, tagInfoModelAssembler);
    }

    @Override
    public TagInfoEntityRepresentation findById(Long tagInfoId) {
        return tagInfoModelAssembler.toModel(tagInfoService.findById(tagInfoId));
    }

    @Override
    public void update(Long tagInfoId, TagInfoEditableRepresentation tagInfoRepresentation) {
        tagInfoService.update(tagInfoId, tagInfoMapper.toEntity(tagInfoRepresentation));
    }

    @Override
    public void delete(Long tagInfoId) {
        tagInfoService.delete(tagInfoId);
    }
}
