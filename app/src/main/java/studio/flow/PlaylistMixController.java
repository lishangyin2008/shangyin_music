package studio.flow;

import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Executor;
import studio.flow.Library.Playlist;
import studio.flow.auth.AuthManager;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/** Only explicit confirmation applies a prepared mix. Activity retains the document picker. */
final class PlaylistMixController {
    private final Main host;
    private final Executor lists;
    private long scope;
    private boolean preparingMix;

    PlaylistMixController(Main host, Executor lists) {
        this.host = host;
        this.lists = lists;
    }

    void invalidate() { scope++; }

    private void writeBackToNetease(List<Long> candidates,int missingCount,Runnable afterSuccess){
        if(host.media.offline()){host.notice("仅本地模式下无法写回平台");return;}
        long owner = scope;
        String cookie=AuthManager.get(host).cookie(OnlineTrack.Platform.NETEASE);
        if(cookie.isEmpty()){host.notice("请先绑定网易云账号");return;}
        if(candidates.isEmpty()){host.notice("没有含网易云 ID 的可写回曲目，已保留本机歌单");return;}
        ArrayList<RemotePlaylist> writable=new ArrayList<>();
        for(RemotePlaylist rp:host.ui.neteaseCreated)if(!rp.subscribed&&rp.id>0)writable.add(rp);
        if(writable.isEmpty()){host.notice("未找到可写入的自建网易云歌单，请先刷新歌单");return;}
        String[] names=new String[writable.size()];
        for(int i=0;i<writable.size();i++)names[i]=writable.get(i).name+" · "+writable.get(i).trackCount+" 首";
        host.styleGlassDialog(new android.app.AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("选择目标网易云自建歌单")
            .setItems(names,(d,idx)->{
                if (owner == scope) confirmNeteaseWrite(writable.get(idx),candidates,missingCount,cookie,afterSuccess);
            })
            .setNegativeButton("取消",null).create());
    }
    private void confirmNeteaseWrite(RemotePlaylist target,List<Long> candidates,int missingCount,String cookie,Runnable afterSuccess){
        if(preparingMix){host.notice("正在准备歌单操作");return;}
        long owner = scope;
        preparingMix=true;host.notice("正在核对目标歌单既有曲目");
        lists.execute(()->{
            try{
                Set<Long> existing=Netease.fetchPlaylistTrackIds(target.id,cookie);
                List<Long> fresh=Netease.filterWriteIds(existing,candidates);
                int skipped=Math.max(0,candidates.size()-fresh.size());
                host.main.post(()->{
                    preparingMix=false;
                    if (owner != scope || host.isDestroyed() || host.media == null) return;
                    String msg="目标："+target.name+"\n将新增 "+fresh.size()+" 首 · 已存在跳过 "+skipped+" 首"
                        +(missingCount>0?" · 无网易云 ID 跳过 "+missingCount+" 首":"")
                        +"\n源歌单保持不变，按 50 首/批写入。";
                    android.app.AlertDialog.Builder b=new android.app.AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle("确认写回网易云？").setMessage(msg).setNegativeButton("取消",null);
                    if(!fresh.isEmpty())b.setPositiveButton("确认写入",(d,w)->{
                        if (owner == scope) executeNeteaseWrite(target,fresh,skipped,cookie,afterSuccess);
                    });
                    host.styleGlassDialog(b.create());
                });
            }catch(Exception e){
                host.main.post(()->{preparingMix=false;if(owner==scope && !host.isDestroyed())host.notice("核对失败："+NetworkGate.reason(e));});
            }
        });
    }
    private void executeNeteaseWrite(RemotePlaylist target,List<Long> fresh,int skippedBefore,String cookie,Runnable afterSuccess){
        long owner = scope;
        host.notice("正在写回网易云歌单…");
        lists.execute(()->{
            try{
                Netease.WriteResult r=Netease.addTracksToPlaylist(target.id,fresh,cookie);
                String msg="已写回「"+target.name+"」：新增 "+r.added+" · 跳过 "+(skippedBefore+r.skippedExisting)
                    +(r.failed>0?" · 失败 "+r.failed:"")
                    +(r.error.isEmpty()?"":"（"+r.error+"）");
                host.main.post(()->{
                    if(owner != scope || host.isDestroyed())return;
                    if(r.added>0)target.trackCount+=r.added;
                    if(r.added>0&&afterSuccess!=null)afterSuccess.run();
                    host.notice(msg);
                });
            }catch(Exception e){
                host.main.post(()->{if(owner==scope && !host.isDestroyed())host.notice("写回失败（已保留本机结果）："+NetworkGate.reason(e));});
            }
        });
    }
    void syncLocalPlaylist(){
        long owner = scope;
        Playlist pl=host.lib.findPlaylist(host.ui.activePlaylistId);
        if(pl==null)return;
        String[] opts={"歌单内去重（按精确匹配）","写回到网易云自建歌单","导出清单（UTF-8 CSV）"};
        host.styleGlassDialog(new android.app.AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("整合与同步 · "+pl.name).setItems(opts,(d,i)->{
                if (owner != scope) return;
                if(i==0){
                    int removed=host.lib.dedupePlaylist(pl);
                    if(removed>0){host.media.store();host.canvas.invalidate();host.notice("已移除 "+removed+" 首重复曲目");}
                    else host.notice("歌单内没有重复曲目");
                }else if(i==1){
                    ArrayList<OnlineTrack> tracks=PlaylistMix.fromSongs(host.lib,pl.songIds);
                    LinkedHashSet<Long> neIds=new LinkedHashSet<>();int miss=0;
                    for(OnlineTrack t:tracks){if(t.neteaseId>0)neIds.add(t.neteaseId);else miss++;}
                    writeBackToNetease(new ArrayList<>(neIds),miss,null);
                }else if(i==2){
                    String csv=PlaylistMix.exportCsv(PlaylistMix.fromSongs(host.lib,pl.songIds));
                    host.startExportCsv(pl.name+".csv",csv);
                }
            }).setNegativeButton("取消",null).create());
    }
    void reviewMix(){
        if(host.ui.fusion.size()==0){host.notice("先勾选歌曲");return;}
        if(preparingMix){host.notice("正在核对重复曲目");return;}
        long owner = scope;
        ArrayList<Playlist> targets=new ArrayList<>(host.lib.playlists);
        Playlist preferred=host.ui.folder();
        targets.remove(preferred);
        String[] options=new String[targets.size()+4];
        options[0]="合并到「"+(preferred==null?Studio.QUICK_NAME:preferred.name)+"」";
        options[1]="＋ 新建本机歌单";
        options[2]="↗ 写回到网易云自建歌单";
        options[3]="↓ 导出整合清单（CSV）";
        for(int i=0;i<targets.size();i++)options[i+4]=targets.get(i).name+" · "+targets.get(i).songIds.size()+" 首";
        host.styleGlassDialog(new android.app.AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("融合与整合（"+host.ui.fusion.size()+" 首）").setItems(options,(d,i)->{
                if (owner != scope) return;
                if(i==0){planMix(preferred,Studio.QUICK_NAME,false);return;}
                if(i==2){planMix(null,"",true);return;}
                if(i==3){
                    PlaylistMix.Plan draft=host.ui.fusion.snapshot(host.lib,null,"导出清单");
                    lists.execute(()->{
                        draft.prepare();
                        String csv=draft.exportCsv();
                        host.main.post(()->{if(owner == scope && !host.isDestroyed())host.startExportCsv("商隐融合歌单-"+java.time.LocalDate.now()+".csv",csv);});
                    });
                    return;
                }
                if(i>=4){planMix(targets.get(i-4),"",false);return;}
                EditText input=new EditText(host);input.setSingleLine();input.setTextColor(Theme.TEXT_PRIMARY);
                input.setText("融合歌单 · "+java.time.LocalDate.now());input.selectAll();
                host.styleGlassDialog(new android.app.AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("新歌单名称").setView(input).setNegativeButton("取消",null)
                    .setPositiveButton("预览",(dialog,which)->{if(owner==scope)planMix(null,input.getText().toString().trim(),false);}).create());
            }).setNegativeButton("返回",null).create());
    }
    private void planMix(Playlist target,String name,boolean writeRemote){
        if(preparingMix||host.ui.fusion.size()==0||host.isDestroyed())return;
        long owner = scope;
        PlaylistMix.Plan draft=host.ui.fusion.snapshot(host.lib,target,name.isEmpty()?"融合歌单":name);
        preparingMix=true;host.notice("正在核对重复曲目");
        lists.execute(()->{
            draft.prepare();
            host.main.post(()->{
                preparingMix=false;
                if(owner != scope || host.isDestroyed()||host.isFinishing()||host.media==null||host.ui.fusion.revision!=draft.selectionRevision)return;
                if(writeRemote){
                    writeBackToNetease(draft.neteaseIds(),draft.missingNeteaseId,()->host.ui.fusion.clear());
                    return;
                }
                String summary=draft.name+"\n"+draft.summaryLine();
                android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(summary).setAdapter(new ArrayAdapter<String>(host,android.R.layout.simple_list_item_1,draft.lines){
                        public View getView(int pos,View view,ViewGroup parent){
                            TextView row=(TextView)super.getView(pos,view,parent);row.setTextColor(Theme.TEXT_PRIMARY);
                            row.setTextSize(14);row.setSingleLine(false);row.setMaxLines(3);return row;
                        }
                    },null).setNegativeButton("返回",null)
                    .setNeutralButton("导出 CSV",(d,w)->{if(owner==scope)host.startExportCsv(draft.name+".csv",draft.exportCsv());});
                if(!draft.added.isEmpty())dialog.setPositiveButton("确认合并",(d,which)->{
                    if(owner != scope || host.media==null||host.isDestroyed())return;
                    Playlist dst=draft.apply(host.lib,host.ui.fusion);
                    if(dst==null){host.notice("资料库或勾选已变化，请重新预览");return;}
                    host.chooseFolder(dst);host.media.store();host.ui.activePlaylistId=dst.id;host.showSheet("playlistView");
                    host.notice("已追加 "+draft.added.size()+" 首 · 原歌单未修改");
                });
                host.styleGlassDialog(dialog.create());
            });
        });
    }
    void saveSnapshot() {
        RemotePlaylist pl=host.ui.activeExtPlaylist;
        if(pl==null||pl.tracks.isEmpty()){host.notice("请等待曲目加载");return;}
        if(host.ui.extTracksLoading){host.notice("剩余曲目还在同步，请稍后保存");return;}
        if(host.ui.extRetry){host.notice("同步中断，请重试后再保存");return;}
        if(pl.trackCount>pl.tracks.size()){host.notice("曲目不完整，请刷新后再保存");return;}
        if(preparingMix){host.notice("正在准备歌单快照");return;}
        String title=pl.name+" · "+pl.platform.label+" · "+java.time.LocalDate.now();
        long owner = scope;
        PlaylistMix.Plan snap=PlaylistMix.snapshotTracks(host.lib,null,title,pl.tracks);
        preparingMix=true;host.notice("正在后台保存歌单快照…");
        lists.execute(()->{
            snap.prepare();
            host.main.post(()->{
                preparingMix=false;
                if (host.isDestroyed() || host.media == null) return;
                if (owner != scope) return;
                Playlist dst=snap.apply(host.lib,null);
                if(dst==null){host.notice(snap.added.isEmpty()?"歌单暂无可保存曲目":"资料库已变化，请重试");return;}
                host.media.store();host.ui.activePlaylistId=dst.id;host.showSheet("playlistView");
                host.notice("已保存 "+snap.added.size()+" 首 · "+snap.summaryLine());
            });
        });
    }
}
