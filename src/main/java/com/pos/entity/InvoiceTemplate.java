package com.pos.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "invoice_templates")
public class InvoiceTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 500)
    private String headerText;

    @Column(length = 500)
    private String footerText;

    @Column(nullable = false)
    private boolean showTaxBreakdown = true;

    @Column(nullable = false)
    private boolean defaultTemplate = false;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getHeaderText() { return headerText; }
    public void setHeaderText(String headerText) { this.headerText = headerText; }
    public String getFooterText() { return footerText; }
    public void setFooterText(String footerText) { this.footerText = footerText; }
    public boolean isShowTaxBreakdown() { return showTaxBreakdown; }
    public void setShowTaxBreakdown(boolean showTaxBreakdown) { this.showTaxBreakdown = showTaxBreakdown; }
    public boolean isDefaultTemplate() { return defaultTemplate; }
    public void setDefaultTemplate(boolean defaultTemplate) { this.defaultTemplate = defaultTemplate; }
}
