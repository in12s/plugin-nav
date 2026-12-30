package cn.in12.nav;

/**
 * POST /ai 的请求体：提示词、应用方式与数量软约束。
 * 应用方式只在后台「应用到站点」时生效（追加 / 合并同名 / 替换全部），服务端仅用于生成提示。
 */
public class NavAiRequest {

    public static final String MODE_APPEND = "append";
    public static final String MODE_MERGE = "merge";
    public static final String MODE_REPLACE = "replace";

    private String prompt;
    /** 指定的语言模型名（AI Foundation 中 AiModel 的 metadata.name）；为空时使用默认语言模型。 */
    private String modelName;
    private String mode = MODE_APPEND;
    private int groupCount = 2;
    private int itemsPerGroup = 8;

    public String getPrompt() {
        return prompt;
    }

    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public int getGroupCount() {
        return groupCount;
    }

    public void setGroupCount(int groupCount) {
        this.groupCount = groupCount;
    }

    public int getItemsPerGroup() {
        return itemsPerGroup;
    }

    public void setItemsPerGroup(int itemsPerGroup) {
        this.itemsPerGroup = itemsPerGroup;
    }
}
