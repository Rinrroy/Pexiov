"""反馈删除事务提交后，由应用接口、网页后台和管理命令统一清理附件。"""

import logging
import os
import re
import shutil


def cleanup_attachments(directory: str, row_id: str) -> None:
    try:
        if not directory or not re.fullmatch(r"PX-[0-9A-F]{8}", row_id):
            raise ValueError("无效的附件目录或反馈编号")
        root = os.path.realpath(directory)
        folder = os.path.join(root, row_id)
        if os.path.realpath(folder) != folder or os.path.islink(folder):
            raise ValueError("附件目录必须是附件根目录下的直接子目录")
        shutil.rmtree(folder)
    except FileNotFoundError:
        # 未上传附件的反馈没有对应目录。
        return
    except (OSError, ValueError) as error:
        logging.getLogger(__name__).error("反馈 %r 已删除，附件清理失败：%s", row_id, error)
