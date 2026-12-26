package com.risk.dshr.importer;

import com.risk.dshr.importer.model.MetadataSnapshot;

public interface MetadataParser {

    MetadataSnapshot parse(String content);
}