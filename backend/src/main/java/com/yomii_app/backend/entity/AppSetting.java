package com.yomii_app.backend.entity;

import jakarta.persistence.*;

// Cài đặt chỉnh được trên admin (GA13), dạng khóa - giá trị
@Entity
@Table(name = "app_setting")
public class AppSetting {
    @Id
    @Column(name = "setting_key", length = 60)
    private String key;

    @Column(name = "setting_value", length = 255, nullable = false)
    private String value;

    public AppSetting() {}

    public AppSetting(String key, String value) {
        this.key = key;
        this.value = value;
    }

    public String getKey() { return key; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
}
