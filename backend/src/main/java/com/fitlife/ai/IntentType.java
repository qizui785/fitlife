package com.fitlife.ai;

/**
 * 用户输入归类，决定后续走哪条处理链路
 */
public enum IntentType {

    /** 记录吃了什么 */
    LOG_FOOD,

    /** 查询今天/某天的摄入与剩余额度 */
    QUERY_STATUS,

    /** 体重趋势与变化 */
    QUERY_TREND,

    /** 让助手推荐这一餐吃什么 */
    RECOMMEND,

    /** 识别不出来，走兜底话术 */
    UNKNOWN
}
