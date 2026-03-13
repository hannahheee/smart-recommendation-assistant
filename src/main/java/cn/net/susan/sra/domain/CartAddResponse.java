package cn.net.susan.sra.domain;

/**
 * 加入购物车响应
 * 返回加入结果以及当前购物车数量汇总
 */
public class CartAddResponse {
    /**
     * 是否加入成功
     */
    private boolean added;

    /**
     * 当前购物车商品总数量
     */
    private int cartQuantityTotal;

    public boolean isAdded() {
        return added;
    }

    public void setAdded(boolean added) {
        this.added = added;
    }

    public int getCartQuantityTotal() {
        return cartQuantityTotal;
    }

    public void setCartQuantityTotal(int cartQuantityTotal) {
        this.cartQuantityTotal = cartQuantityTotal;
    }
}
