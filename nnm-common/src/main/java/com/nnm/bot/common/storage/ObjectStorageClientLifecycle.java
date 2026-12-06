package com.nnm.bot.common.storage;

import jakarta.annotation.Resource;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;

/** Spring 容器关闭时释放共享 OkHttp 连接池和调度线程。 */
@Component
public class ObjectStorageClientLifecycle implements DisposableBean {

    /** 在 Spring 停机时关闭对象存储客户端持有的网络资源。 */
    @Resource
    private OkHttpClient objectStorageHttpClient;

    /** 销毁当前组件占用的底层资源。 */
    @Override
    public void destroy() {
        objectStorageHttpClient.connectionPool().evictAll();
        objectStorageHttpClient.dispatcher().executorService().shutdown();
    }
}
