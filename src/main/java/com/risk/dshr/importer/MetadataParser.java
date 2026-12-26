package com.risk.dshr.importer;

import com.risk.dshr.importer.model.MetadataGroupParseResult;
import com.risk.dshr.importer.model.MetadataSnapshot;

import java.util.List;

/**
 * 元数据解析器统一接口。
 *
 * CSV 和 JSON 解析器均实现该接口。
 *
 * parse：
 * 严格解析模式，任何错误都会导致整体解析失败。
 *
 * parseGroups：
 * 插件组级容错解析模式，一个插件组失败不会阻断其他插件组。
 */
public interface MetadataParser {

    /**
     * 严格解析整个元数据文件。
     *
     * @param content 文件内容
     * @return 元数据快照
     */
    MetadataSnapshot parse(String content);

    /**
     * 插件组级容错解析。
     *
     * 默认实现用于兼容尚未实现插件组隔离能力的旧解析器。
     *
     * CSV 和 JSON 解析器应分别覆盖此方法，
     * 实现真正的插件组级隔离。
     *
     * @param content 文件内容
     * @return 插件组解析结果
     */
    default MetadataGroupParseResult parseGroups(String content) {
        MetadataSnapshot snapshot = parse(content);

        return new MetadataGroupParseResult(
                snapshot,
                List.of(),
                List.of()
        );
    }
}