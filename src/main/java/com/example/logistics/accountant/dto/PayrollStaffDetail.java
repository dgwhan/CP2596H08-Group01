package com.example.logistics.accountant.dto;

import com.example.logistics.entities.PayrollPeriod;

public record PayrollStaffDetail(
                PayrollPeriod period,
                PayrollLineDetail lineDetail,
                long orderCount,
                long tripCount,
                long otherCount) {

}
