package com.my.televip.virtuals.messenger;

import com.my.televip.Class.ClassNames;
import com.my.televip.Class.ClassLoad;
import com.my.televip.obfuscate.AutomationResolver;
import com.my.televip.virtuals.tgnet.TLRPC;

import com.my.televip.reflect.XReflect;

public class MessageObject {

    private final Object messageObject;

    public MessageObject(Object obj){
        this.messageObject = obj;
    }

    public TLRPC.Message getMessageOwner(){
        if (messageObject == null) return null;
        Object owner = XReflect.getObjectField(messageObject, AutomationResolver.resolve("MessageObject","messageOwner", AutomationResolver.ResolverType.Field));
        return owner != null ? new TLRPC.Message(owner) : null;
    }

    /**
     * The client's own getDialogId() only returns getDialogId(messageOwner), so that is called
     * instead: "MessageObject#getDialogId" maps to the static overload, and on renamed builds
     * (Nekogram, Cherrygram) the instance one has another name, so calling it failed there.
     */
    public long getDialogId() {
        TLRPC.Message owner = getMessageOwner();
        return owner != null ? getDialogId(owner) : 0L;
    }

    public boolean isVoice() {
        if (messageObject == null) return false;
        return (boolean) XReflect.callMethod(messageObject, AutomationResolver.resolve("MessageObject", "isVoice", AutomationResolver.ResolverType.Method));
    }

    public static long getDialogId(TLRPC.Message message) {
        return (long) XReflect.callStaticMethod(ClassLoad.getClass(ClassNames.MESSAGE_OBJECT), AutomationResolver.resolve("MessageObject", "getDialogId", AutomationResolver.ResolverType.Method), message.message);
    }

    public Object getMessageObject(){
        return messageObject;
    }

}
