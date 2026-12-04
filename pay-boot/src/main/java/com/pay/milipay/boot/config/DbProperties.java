package com.pay.milipay.boot.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 五个 schema 的连接参数。密码只从环境变量注入，不写进仓库。
 */
@ConfigurationProperties(prefix = "pay.db")
public class DbProperties {

    private boolean enabled;

    private Endpoint platform = new Endpoint();
    private Endpoint tenant = new Endpoint();
    private Endpoint summary = new Endpoint();
    private Endpoint archive = new Endpoint();
    private Endpoint sandbox = new Endpoint();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Endpoint getPlatform() {
        return platform;
    }

    public void setPlatform(Endpoint platform) {
        this.platform = platform;
    }

    public Endpoint getTenant() {
        return tenant;
    }

    public void setTenant(Endpoint tenant) {
        this.tenant = tenant;
    }

    public Endpoint getSummary() {
        return summary;
    }

    public void setSummary(Endpoint summary) {
        this.summary = summary;
    }

    public Endpoint getArchive() {
        return archive;
    }

    public void setArchive(Endpoint archive) {
        this.archive = archive;
    }

    public Endpoint getSandbox() {
        return sandbox;
    }

    public void setSandbox(Endpoint sandbox) {
        this.sandbox = sandbox;
    }

    public static class Endpoint {

        private String url;
        private String username;
        private String password;
        private int maximumPoolSize = 10;
        private boolean readOnly;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public int getMaximumPoolSize() {
            return maximumPoolSize;
        }

        public void setMaximumPoolSize(int maximumPoolSize) {
            this.maximumPoolSize = maximumPoolSize;
        }

        public boolean isReadOnly() {
            return readOnly;
        }

        public void setReadOnly(boolean readOnly) {
            this.readOnly = readOnly;
        }
    }
}
