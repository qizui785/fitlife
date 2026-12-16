package com.fitlife.context;

import com.fitlife.common.BizException;
import com.fitlife.entity.User;

/**
 * 当前登录用户上下文，由 LoginInterceptor 写入，Service 层直接取用
 */
public class UserContext {

    private static final ThreadLocal<User> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(User user) {
        HOLDER.set(user);
    }

    public static User get() {
        return HOLDER.get();
    }

    public static Long userId() {
        User user = HOLDER.get();
        if (user == null) {
            throw new BizException(401, "未登录");
        }
        return user.getId();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
