/**
 * stats 领域模块（02 §3.1 / §3.2）：数据统计支撑能力，**只读**各模块数据、不参与业务写入
 * （02 §3.2 规则 5）。学习统计/面试统计/看板统计在此聚合，被门户、个人中心、数据概览、
 * 学员管理消费（01 §支撑能力）。
 *
 * <p>包内分层：service · mapper · dto。聚合 SQL 直读业务表（只读口径），
 * 不引入各业务模块的 Mapper 与实体；调用方（如 student 模块）仅依赖本模块 Service + DTO。
 */
package com.yunshu.zhixue.modules.stats;
