-- AI 辅助数据修正（ZCode）。
-- V10 已把书目封面换成本站原创示意设计，但 V4、V9 写入的商品简介仍写着“封面按来源直接引用”。
-- 这里同步更正简介文字；原始封面地址仍保存在 data/catalog.json 的 sourceImageUrl 中备查。
UPDATE product
SET description = REPLACE(
        REPLACE(
            description,
            '封面按来源服务建议直接引用',
            '封面为本站原创书目示意设计，非出版社实物封面'
        ),
        '封面按来源展示建议直接引用',
        '封面为本站原创书目示意设计，非出版社实物封面'
    )
WHERE source_type = 'OPEN_LIBRARY';
