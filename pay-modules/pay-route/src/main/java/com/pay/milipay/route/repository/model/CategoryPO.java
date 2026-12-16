package com.pay.milipay.route.repository.model;

/** category（类目字典）只读投影：grant 类目校验只需 code/forbidden/status 三列。 */
@com.baomidou.mybatisplus.annotation.TableName("category")
public class CategoryPO {
    @com.baomidou.mybatisplus.annotation.TableId(value = "id", type = com.baomidou.mybatisplus.annotation.IdType.AUTO)
    public Long id;

    /** category_code */
    public String categoryCode;

    /** forbidden */
    public Integer forbidden;

    /** status */
    public String status;
}
