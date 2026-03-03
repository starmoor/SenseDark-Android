package com.starmoor.sensedark;

interface ISenseDarkShellService {
    void destroy() = 16777114;
    int execCommand(in String[] command) = 1;
}
