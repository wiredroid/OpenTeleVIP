package com.my.televip.virtuals.ui;

import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.virtuals.ActionBar.ActionBarMenuItem;

import com.my.televip.reflect.XReflect;

public class ProfileActivity {

    Object profileActivity;

    public ProfileActivity(Object obj){
        profileActivity = obj;
    }

    public long getChatId(){
        return XReflect.getLongField(profileActivity, AutomationResolver.resolve("ProfileActivity", "chatId", AutomationResolver.ResolverType.Field));
    }

    public long getUserId(){
        return XReflect.getLongField(profileActivity, AutomationResolver.resolve("ProfileActivity", "userId", AutomationResolver.ResolverType.Field));
    }

    public Object[] getNameTextView(){
        return asViewArray(XReflect.getObjectField(profileActivity, AutomationResolver.resolve("ProfileActivity", "nameTextView", AutomationResolver.ResolverType.Field)));
    }

    public Object[] getOnlineTextView(){
        return asViewArray(XReflect.getObjectField(profileActivity, AutomationResolver.resolve("ProfileActivity", "onlineTextView", AutomationResolver.ResolverType.Field)));
    }

    /** Wraps Telegram 13.4+'s single view field into a 2-slot array so callers reading [1] work across versions. */
    public static Object[] asViewArray(Object value) {
        if (value == null) return null;
        if (value instanceof Object[]) return (Object[]) value;
        return new Object[]{null, value};
    }

    public ActionBarMenuItem getOtherItem(){
        return new ActionBarMenuItem(XReflect.getObjectField(profileActivity, AutomationResolver.resolve("ProfileActivity", "otherItem", AutomationResolver.ResolverType.Field)));
    }


    public BaseFragment getBaseFragment(){
        return new BaseFragment(profileActivity);
    }
}
