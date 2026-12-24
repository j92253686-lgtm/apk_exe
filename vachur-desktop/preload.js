const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('vachurDesktop', {
  toggleFullscreen: () => ipcRenderer.send('toggle-fullscreen'),
  setUiHidden: h => ipcRenderer.send('ui-hidden', !!h),
});
