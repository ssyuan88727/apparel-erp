package com.apparel.erp.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSupplierRequest(
        @NotBlank(message = "廠商代碼不可為空")
        @Size(max = 64, message = "廠商代碼長度不可超過 64 字元")
        String supplierCode,

        @NotBlank(message = "廠商名稱不可為空")
        @Size(max = 200, message = "廠商名稱長度不可超過 200 字元")
        String name,

        @Size(max = 100, message = "聯絡人長度不可超過 100 字元")
        String contactName,

        @Size(max = 50, message = "電話長度不可超過 50 字元")
        String phone,

        @Size(max = 200, message = "銀行帳號長度不可超過 200 字元")
        String bankAccount,

        @Size(max = 500, message = "備註長度不可超過 500 字元")
        String note
) {
}
