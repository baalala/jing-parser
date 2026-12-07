package com.mingyue.jing;

import java.util.ArrayList;
import java.util.List;

/** 一次解析的结果。 */
public class Result {

    public String title = "";
    public String author = "";
    public String vid = "";
    public String via = "";           // 走的哪条路
    public String input = "";         // 原始输入（分享文本）
    public String code = "";          // 从分享链接里截出来的短链码

    public List<Item> items = new ArrayList<Item>();

    public Item first() {
        return items.isEmpty() ? null : items.get(0);
    }

    public boolean isGallery() {
        Item it = first();
        return it != null && it.kind == Item.IMAGE;
    }
}
