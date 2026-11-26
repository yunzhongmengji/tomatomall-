package com.tomatomall.common;

public class TomatomallException extends RuntimeException {

    public TomatomallException() {
    }

    public TomatomallException(String message) {
        super(message);
    }

    /**
     * 丢出一个异常
     *
     * @param message
     */
    public static void fail(String message) {
        throw new TomatomallException(message);
    }

}
