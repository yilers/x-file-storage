package io.github.yilers.x.file.storage.core;

import io.github.yilers.x.file.storage.core.hash.HashCalculatorManager;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.function.Consumer;
import lombok.AccessLevel;
import lombok.Getter;

/**
 * 增强版本的 InputStream ，可以带进度监听、计算哈希等功能
 */
@Getter
public class InputStreamPlus extends FilterInputStream {
    protected boolean readFlag;
    protected boolean finishFlag;
    protected long progressSize;
    protected final Long allSize;
    protected final ProgressListener listener;
    protected final HashCalculatorManager hashCalculatorManager;
    protected int markFlag;

    @Getter(AccessLevel.NONE)
    private boolean finishOnEof = true;

    public InputStreamPlus(InputStream in, Consumer<Long> listener) {
        this(
                in,
                new ProgressListener() {
                    @Override
                    public void start() {}

                    @Override
                    public void progress(long progressSize, Long allSize) {
                        listener.accept(progressSize);
                    }

                    @Override
                    public void finish() {}
                },
                null);
    }

    public InputStreamPlus(InputStream in, ProgressListener listener, Long allSize) {
        this(in, listener, allSize, null);
    }

    public InputStreamPlus(
            InputStream in, ProgressListener listener, Long allSize, HashCalculatorManager hashCalculatorManager) {
        super(in);
        this.listener = listener;
        this.allSize = allSize;
        this.hashCalculatorManager = hashCalculatorManager;
    }

    @Override
    public long skip(long n) throws IOException {
        long skip = super.skip(n);
        onProgress(skip);
        return skip;
    }

    @Override
    public int read() throws IOException {
        int b = super.read();
        onProgress(b == -1 ? -1 : 1);
        if (this.markFlag == 0 && hashCalculatorManager != null && b > -1) {
            hashCalculatorManager.update(new byte[] {(byte) b});
        }
        return b;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        onStart();
        int bytes = super.read(b, off, len);
        if (this.markFlag == 0 && hashCalculatorManager != null && bytes > 0) {
            hashCalculatorManager.update(Arrays.copyOfRange(b, off, off + bytes));
        }
        onProgress(bytes);
        return bytes;
    }

    @Override
    public boolean markSupported() {
        return false;
    }

    @Override
    public synchronized void mark(int readlimit) {
        super.mark(readlimit);
        this.markFlag++;
    }

    @Override
    public synchronized void reset() throws IOException {
        super.reset();
        this.markFlag--;
    }

    /**
     * 触发开始
     */
    private void onStart() {
        if (this.markFlag > 0) return;
        if (this.readFlag) return;
        this.readFlag = true;
        if (this.listener != null) this.listener.start();
    }

    /**
     * 触发进度变动
     */
    protected void onProgress(long size) {
        if (this.markFlag > 0) return;
        if (size > 0) {
            progressSize += size;
            if (this.listener != null) this.listener.progress(progressSize, allSize);
        } else if (size < 0 && finishOnEof) {
            finish();
        }
    }

    /**
     * 将完成回调交给调用方，由调用方在传输成功后调用 {@link #finish()}。
     */
    public void deferFinish() {
        finishOnEof = false;
    }

    /**
     * 触发完成回调，重复调用只通知一次。
     */
    public void finish() {
        if (this.markFlag > 0) return;
        if (this.finishFlag) return;
        this.finishFlag = true;
        if (this.listener != null) this.listener.finish();
    }
}
