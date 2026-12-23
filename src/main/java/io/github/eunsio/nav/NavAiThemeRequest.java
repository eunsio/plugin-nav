package io.github.eunsio.nav;

import java.util.ArrayList;
import java.util.List;

/**
 * POST /ai-theme 的请求体：新的样式需求、当前主题（合并基准）与最近对话历史。
 * 历史只用于多轮微调（如「再暗一点」「圆角大一些」），由服务端截断后拼进提示词。
 */
public class NavAiThemeRequest {

    private String prompt;
    /** 当前正在编辑的主题（未保存的草稿），模型只返回要改动的字段并合并到它上面。 */
    private NavConfig.Theme current;
    private List<Turn> history = new ArrayList<>();

    public String getPrompt() {
        return prompt;
    }

    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }

    public NavConfig.Theme getCurrent() {
        return current;
    }

    public void setCurrent(NavConfig.Theme current) {
        this.current = current;
    }

    public List<Turn> getHistory() {
        return history;
    }

    public void setHistory(List<Turn> history) {
        this.history = history;
    }

    /** 一轮对话：用户描述（role=user）或助手返回的主题 JSON 摘要（role=assistant）。 */
    public static class Turn {

        private String role;
        private String content;

        public Turn() {}

        public Turn(String role, String content) {
            this.role = role;
            this.content = content;
        }

        public String getRole() {
            return role;
        }

        public void setRole(String role) {
            this.role = role;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }
    }
}
