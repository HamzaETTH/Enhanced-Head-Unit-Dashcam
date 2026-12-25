.class Lcom/fvision/camera/view/customview/MyDialog$3;
.super Ljava/lang/Object;
.source "MyDialog.java"

# interfaces
.implements Landroid/view/View$OnClickListener;


# annotations
.annotation system Ldalvik/annotation/EnclosingMethod;
    value = Lcom/fvision/camera/view/customview/MyDialog;->initView()V
.end annotation

.annotation system Ldalvik/annotation/InnerClass;
    accessFlags = 0x0
    name = null
.end annotation


# instance fields
.field final synthetic this$0:Lcom/fvision/camera/view/customview/MyDialog;


# direct methods
.method constructor <init>(Lcom/fvision/camera/view/customview/MyDialog;)V
    .locals 0

    .line 49
    iput-object p1, p0, Lcom/fvision/camera/view/customview/MyDialog$3;->this$0:Lcom/fvision/camera/view/customview/MyDialog;

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method


# virtual methods
.method public onClick(Landroid/view/View;)V
    .locals 1

    .line 52
    iget-object v0, p0, Lcom/fvision/camera/view/customview/MyDialog$3;->this$0:Lcom/fvision/camera/view/customview/MyDialog;

    invoke-virtual {v0}, Lcom/fvision/camera/view/customview/MyDialog;->dismiss()V

    .line 53
    iget-object v0, p0, Lcom/fvision/camera/view/customview/MyDialog$3;->this$0:Lcom/fvision/camera/view/customview/MyDialog;

    invoke-static {v0}, Lcom/fvision/camera/view/customview/MyDialog;->access$000(Lcom/fvision/camera/view/customview/MyDialog;)Lcom/fvision/camera/view/customview/MyDialog$OnFloatWindonsClickLinteners;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 54
    iget-object v0, p0, Lcom/fvision/camera/view/customview/MyDialog$3;->this$0:Lcom/fvision/camera/view/customview/MyDialog;

    invoke-static {v0}, Lcom/fvision/camera/view/customview/MyDialog;->access$000(Lcom/fvision/camera/view/customview/MyDialog;)Lcom/fvision/camera/view/customview/MyDialog$OnFloatWindonsClickLinteners;

    move-result-object v0

    invoke-interface {v0, p1}, Lcom/fvision/camera/view/customview/MyDialog$OnFloatWindonsClickLinteners;->onDownload(Landroid/view/View;)V

    :cond_0
    return-void
.end method
